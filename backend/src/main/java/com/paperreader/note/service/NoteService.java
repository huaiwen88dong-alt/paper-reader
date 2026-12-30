package com.paperreader.note.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.note.entity.Note;
import com.paperreader.note.dto.request.*;
import com.paperreader.note.dto.response.NoteResponse;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.Set;
@Service
public class NoteService {
    private final NoteMapper notes;
    private final AuthService auth;
    private final PaperService papers;
    public NoteService(NoteMapper notes,AuthService auth,PaperService papers) { this.notes=notes;this.auth=auth;this.papers=papers; }
    @Transactional
    public NoteResponse create(String userId,String paperId,CreateNoteRequest body) {
        auth.currentUser(userId);
        long uid=id(userId), pid=id(paperId);
        papers.forRecord(uid, pid);
        String type=body.type()==null?"GENERAL":body.type();
        validate(type,body.title(),body.content(),true);
        checkPage(pid,body.pageNo());
        Long source=body.sourceMessageId()==null?null:id(body.sourceMessageId());
        if (source!=null && notes.sourceAllowed(source,uid,pid)!=1) throw error(400,40001,"来源必须是本人同论文的助手消息");
        Note n=new Note();n.userId=uid;n.paperId=pid;n.type=type;n.title=body.title();n.content=body.content();
        n.pageNo=body.pageNo();n.sourceMessageId=source;n.createdAt=LocalDateTime.now(ZoneOffset.UTC);n.updatedAt=n.createdAt;
        notes.insert(n);return NoteResponse.from(n);
    }
    public PageResult<NoteResponse> list(String userId,String paperId,int page,int pageSize) {
        auth.currentUser(userId);
        long uid=id(userId),pid=id(paperId);
        if(page<1||pageSize<1||pageSize>100) throw error(400,40001,"分页不合法");
        // 私人历史不依赖论文当前组授权，撤回发布后仍可读取。
        return new PageResult<>(notes.list(pid,uid,((long)page-1)*pageSize,pageSize).stream().map(NoteResponse::from).toList(),page,pageSize,notes.count(pid,uid));
    }
    public NoteResponse update(String userId,String noteId,UpdateNoteRequest body) {
        Note n=owned(userId,noteId);
        validate(body.type(),body.title(),body.content(),false);checkPage(n.paperId,body.pageNo());
        if(body.type()==null&&body.title()==null&&body.content()==null&&body.pageNo()==null) return NoteResponse.from(n);
        notes.update(n.id,n.userId,body,LocalDateTime.now(ZoneOffset.UTC));
        return NoteResponse.from(owned(userId,noteId));
    }
    public void delete(String userId,String noteId) {
        Note n=owned(userId,noteId);notes.delete(n.id,n.userId);
    }
    private Note owned(String userId,String noteId) {
        auth.currentUser(userId);Note n=notes.findOwned(id(noteId),id(userId));
        if(n==null) throw error(404,40401,"笔记不存在");return n;
    }
    private void checkPage(long paperId,Integer page) {
        if(page==null)return;
        Integer count=notes.pageCount(paperId);
        if(page<1||count==null||page>count) throw error(400,40001,"无法确认合法页码");
    }
    private void validate(String type,String title,String content,boolean required) {
        if((type!=null&&!Set.of("GENERAL","QUESTION","INSIGHT").contains(type)) || (title!=null&&title.length()>200)
                || (required&&content==null) || (content!=null&&(content.isBlank()||content.length()>10000)))
            throw error(400,40001,"笔记参数不合法");
    }
    private long id(String value) {
        try {long n=Long.parseLong(value);if(n<=0)throw new NumberFormatException();return n;}
        catch(NumberFormatException ex){throw error(400,40001,"ID不合法");}
    }
    private BusinessException error(int status,int code,String message){return new BusinessException(HttpStatus.valueOf(status),code,message);}
}
