package com.paperreader.term.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.term.mapper.TermMapper;
import com.paperreader.term.entity.Term;
import com.paperreader.term.dto.request.*;
import com.paperreader.term.dto.response.TermResponse;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.*;
@Service
public class TermService {
    private final TermMapper terms;
    private final AuthService auth;
    private final PaperService papers;
    public TermService(TermMapper terms,AuthService auth,PaperService papers) { this.terms=terms;this.auth=auth;this.papers=papers; }
    public TermResponse create(String userId,String paperId,CreateTermRequest body) {
        auth.currentUser(userId);
        long uid=id(userId), pid=id(paperId);
        papers.detail(userId,paperId);
        validate(body.term(),body.definition(),true);
        Term t=new Term();t.userId=uid;t.paperId=pid;t.term=body.term();t.definition=body.definition();
        t.createdAt=LocalDateTime.now(ZoneOffset.UTC);t.updatedAt=t.createdAt;
        terms.insert(t);return TermResponse.from(t);
    }
    public PageResult<TermResponse> list(String userId,String paperId,String q,int page,int pageSize) {
        auth.currentUser(userId);
        long uid=id(userId),pid=id(paperId);
        if(page<1||pageSize<1||pageSize>100) throw error(400,40001,"分页不合法");
        String search=q==null||q.isBlank()?null:q.trim();
        // 术语库为个人私有数据，读取不依赖论文当前组授权。
        return new PageResult<>(terms.list(pid,uid,search,((long)page-1)*pageSize,pageSize).stream().map(TermResponse::from).toList(),page,pageSize,terms.count(pid,uid,search));
    }
    public TermResponse update(String userId,String termId,UpdateTermRequest body) {
        Term t=owned(userId,termId);
        validate(body.term(),body.definition(),false);
        if(body.term()==null&&body.definition()==null) return TermResponse.from(t);
        terms.update(t.id,t.userId,body,LocalDateTime.now(ZoneOffset.UTC));
        return TermResponse.from(owned(userId,termId));
    }
    public void delete(String userId,String termId) {
        Term t=owned(userId,termId);terms.delete(t.id,t.userId);
    }
    private Term owned(String userId,String termId) {
        auth.currentUser(userId);Term t=terms.findOwned(id(termId),id(userId));
        if(t==null) throw error(404,40401,"术语不存在");return t;
    }
    private void validate(String term,String definition,boolean required) {
        if((required&&(term==null||term.isBlank()||definition==null||definition.isBlank()))
                || (term!=null&&(term.isBlank()||term.length()>200))
                || (definition!=null&&(definition.isBlank()||definition.length()>10000)))
            throw error(400,40001,"术语参数不合法");
    }
    private long id(String value) {
        try {long n=Long.parseLong(value);if(n<=0)throw new NumberFormatException();return n;}
        catch(NumberFormatException ex){throw error(400,40001,"ID不合法");}
    }
    private BusinessException error(int status,int code,String message){return new BusinessException(HttpStatus.valueOf(status),code,message);}
}
