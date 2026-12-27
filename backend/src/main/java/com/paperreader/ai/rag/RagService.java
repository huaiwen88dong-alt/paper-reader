package com.paperreader.ai.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.*;
import com.paperreader.ai.AiData.*;
import com.paperreader.ai.chunk.FixedChunker;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.model.ModelClient;
import com.paperreader.ai.retrieval.RetrievalService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.common.page.PageResult;
import com.paperreader.paper.service.PaperService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class RagService {
    public record Result(AskResult value,boolean repeated) {}
    private final AiRepository repository;
    private final PaperService papers;
    private final RetrievalService retrieval;
    private final ModelClient model;
    private final CitationValidator validator;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final String modelName;
    private final int contextTokens;
    private final Set<Long> active=ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.Semaphore capacity=new java.util.concurrent.Semaphore(2);
    private static final Set<String> MODES=Set.of("ASK","OVERVIEW","EXPLAIN","TRANSLATE","PREREQUISITES","METHOD","INNOVATION");
    public RagService(AiRepository repository,PaperService papers,RetrievalService retrieval,ModelClient model,
                      CitationValidator validator,TransactionTemplate tx,ObjectMapper json,String modelName,int contextTokens) {
        this.repository=repository;this.papers=papers;this.retrieval=retrieval;this.model=model;
        this.validator=validator;this.tx=tx;this.json=json;this.modelName=modelName;this.contextTokens=contextTokens;
    }
    public Conversation conversation(String user,String paper) {
        papers.detail(user,paper);
        return tx.execute(s->repository.getOrCreate(id(user),id(paper)));
    }
    public PageResult<Conversation> conversations(String user,int page,int size) {
        if(page<1 || size<1 || size>100)throw error(400,40001,"分页参数不合法");
        long uid=id(user);
        return new PageResult<>(repository.conversations(uid,page,size),page,size,repository.conversationCount(uid));
    }
    public PageResult<Conversation> paperConversations(String user,String paper,int page,int size) {
        papers.detail(user,paper);
        if(page<1 || size<1 || size>100)throw error(400,40001,"分页参数不合法");
        long uid=id(user),pid=id(paper);
        return new PageResult<>(repository.paperConversations(uid,pid,page,size),page,size,repository.paperConversationCount(uid,pid));
    }
    public Conversation createConversation(String user,String paper,String title) {
        papers.detail(user,paper);
        if(title!=null && (title.isBlank() || title.length()>200))throw error(400,40001,"会话标题不合法");
        long uid=id(user),pid=id(paper);
        return repository.createConversation(uid,pid,title==null||title.isBlank()?null:title.trim());
    }
    public Conversation renameConversation(String user,String conversation,String title) {
        long uid=id(user),cid=id(conversation);
        if(title==null || title.isBlank() || title.length()>200)throw error(400,40001,"会话标题不合法");
        owned(uid,cid,false);
        repository.renameConversation(cid,uid,title.trim());
        return owned(uid,cid,false);
    }
    public void deleteConversation(String user,String conversation) {
        long uid=id(user),cid=id(conversation);
        owned(uid,cid,false);
        tx.executeWithoutResult(s->{ owned(uid,cid,true); repository.deleteConversation(cid,uid); });
    }
    public PageResult<Message> history(String user,String conversation,int page,int size) {
        long cid=id(conversation);
        owned(id(user),cid,false);
        if(page<1 || size<1 || size>100)throw error(400,40001,"分页参数不合法");
        return new PageResult<>(repository.messages(cid,page,size),page,size,
                repository.messageCount(cid));
    }
    private Conversation owned(long user,long conversation,boolean lock) {
        var c=repository.conversation(conversation,user,lock);
        if(c==null)throw error(404,40401,"会话不存在");
        return c;
    }
    public Result ask(String user,String conversation,AskRequest request) {
        validate(request);
        long uid=id(user),cid=id(conversation);
        var c=owned(uid,cid,false);
        if(!active.add(cid))throw error(409,40901,"会话仍有正在处理的请求");
        if(!capacity.tryAcquire()){active.remove(cid);throw error(429,42901,"问答服务繁忙，请稍后重试");}
        Long questionId=null;
        try {
            var paper=papers.detail(user,c.paperId());
            String fingerprint=fingerprint(request);
            var previous=repository.request(cid,request.clientRequestId());
            if(!previous.isEmpty()) {
                var row=previous.get(0);
                if(!fingerprint.equals(row.get("request_fingerprint")))throw error(409,40901,"同一请求编号的内容不能改变");
                if("SUCCEEDED".equals(row.get("request_status")))return new Result(repository.result(((Number)row.get("id")).longValue()),true);
            }
            if(!"READY".equals(paper.parseStatus()) || !"READY".equals(paper.indexStatus()))throw error(409,40902,"论文解析和索引尚未完成");
            if(request.pageNo()!=null && (request.pageNo()<1 || paper.pageCount()==null || request.pageNo()>paper.pageCount()))throw error(400,40001,"页码不合法");
            if(request.selectedText()!=null && request.pageNo()!=null) {
                var pages=repository.pages(id(c.paperId()));
                String text=pages.get(request.pageNo()-1).text();
                if(!text.replaceAll("\\s+","").contains(request.selectedText().replaceAll("\\s+","")))throw error(400,40001,"选中文本与该页原文不符");
            }
            questionId=tx.execute(s->{
                owned(uid,cid,true);
                if(repository.processing(cid))
                    throw error(409,40901,"会话仍有正在处理的请求");
                return repository.beginQuestion(cid,request,fingerprint,contentLabel(request));
            });
            String history=repository.history(cid,1800);
            var spec=modeSpec(request);
            var found=retrieval.retrieve(user,id(c.paperId()),paper.indexVersion(),spec.query()+"\n"+repository.history(cid,400),spec.overview());
            var context=new ArrayList<Chunk>();
            int budget=contextTokens-4500-FixedChunker.estimate(spec.query())-FixedChunker.estimate(history)-FixedChunker.estimate(request.selectedText()==null?"":request.selectedText());
            for(Chunk chunk:found) {
                int cost=FixedChunker.estimate(chunk.content())+100;
                if(cost<=budget){context.add(chunk);budget-=cost;}
            }
            papers.detail(user,c.paperId());
            Answer answer;
            if(context.isEmpty()) answer=new Answer("当前检索范围内没有足够的论文证据，无法可靠回答。","INSUFFICIENT",List.of());
            else {
                String prompt=json.writeValueAsString(Map.of("mode",request.mode(),"question",spec.query(),"history",history,"selectedText",request.selectedText()==null?"":request.selectedText(),
                        "coverageNotice","仅提供检索片段，章节可能未完全覆盖", "chunks",context.stream().map(x->Map.of("chunkId",Long.toString(x.id()),"content",x.content(),"section",x.sectionPath()==null?"未识别":x.sectionPath())).toList()));
                answer=validator.validate(model.complete(prompt).text(),context);
            }
            long qid=questionId;
            tx.executeWithoutResult(s->{
                owned(uid,cid,true);
                var current=papers.detail(user,c.paperId());
                if(!"READY".equals(current.indexStatus()) || current.indexVersion()!=paper.indexVersion())throw error(409,40902,"索引状态已改变，请重试");
                repository.saveAnswer(cid,qid,answer,context,modelName);
            });
            return new Result(repository.result(qid),false);
        } catch(Exception ex) {
            if(questionId!=null)repository.failQuestion(questionId);
            if(ex instanceof BusinessException business)throw business;
            boolean timeout=false;
            for(Throwable cause=ex;cause!=null;cause=cause.getCause())if(cause instanceof java.net.SocketTimeoutException || cause instanceof java.net.http.HttpTimeoutException)timeout=true;
            throw error(timeout?504:502,timeout?50401:50201,timeout?"模型请求超时，请重试同一问题":"模型或检索服务暂不可用，请稍后重试");
        } finally {active.remove(cid);capacity.release();}
    }
    private record ModeSpec(String query,boolean overview) {}
    private ModeSpec modeSpec(AskRequest r) {
        return switch(r.mode()) {
            case "OVERVIEW" -> new ModeSpec("论文概览",true);
            case "PREREQUISITES" -> new ModeSpec(questionOr(r,"本文所需的前置知识"),true);
            case "METHOD" -> new ModeSpec(questionOr(r,"本文的核心方法"),true);
            case "INNOVATION" -> new ModeSpec(questionOr(r,"本文的创新点"),true);
            case "EXPLAIN","TRANSLATE" -> new ModeSpec(r.selectedText()!=null&&!r.selectedText().isBlank()?r.selectedText():r.question(),false);
            default -> new ModeSpec(r.question(),false);
        };
    }
    private String questionOr(AskRequest r,String fallback) {
        return r.question()==null||r.question().isBlank()?fallback:r.question();
    }
    private String contentLabel(AskRequest r) {
        return switch(r.mode()) {
            case "OVERVIEW" -> "生成论文概览";
            case "EXPLAIN" -> r.selectedText()!=null&&!r.selectedText().isBlank()?"解释选中文本":(r.question()!=null?r.question():"解释文本");
            case "TRANSLATE" -> r.selectedText()!=null&&!r.selectedText().isBlank()?"翻译选中文本":(r.question()!=null?r.question():"翻译文本");
            case "PREREQUISITES" -> "整理前置知识";
            case "METHOD" -> "提炼核心方法";
            case "INNOVATION" -> "归纳创新点";
            default -> r.question();
        };
    }
    private String fingerprint(AskRequest request) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request)));}
        catch(Exception ex){throw new IllegalStateException(ex);}
    }
    private void validate(AskRequest r) {
        if(r==null || r.clientRequestId()==null || !r.clientRequestId().matches("[a-zA-Z0-9_-]{1,64}"))throw error(400,40001,"问答参数不合法");
        String mode=r.mode();
        if(!MODES.contains(mode))throw error(400,40001,"问答参数不合法");
        if("ASK".equals(mode) && (r.question()==null || r.question().isBlank()))throw error(400,40001,"问答参数不合法");
        boolean explain=mode.equals("EXPLAIN")||mode.equals("TRANSLATE");
        if(explain && (r.selectedText()==null||r.selectedText().isBlank()) && (r.question()==null||r.question().isBlank()))throw error(400,40001,"解释或翻译需要选中文本或问题");
        if(r.question()!=null && r.question().length()>4000)throw error(400,40001,"问答参数不合法");
        if(r.selectedText()!=null && r.selectedText().length()>8000)throw error(400,40001,"问答参数不合法");
    }
    public static long id(String value) {
        try{long id=Long.parseLong(value);if(id<=0)throw new NumberFormatException();return id;}
        catch(NumberFormatException ex){throw error(400,40001,"ID 不合法");}
    }
    private static BusinessException error(int status,int code,String text){return new BusinessException(HttpStatus.valueOf(status),code,text);}
}
