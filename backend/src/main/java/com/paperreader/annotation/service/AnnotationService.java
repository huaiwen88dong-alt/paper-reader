package com.paperreader.annotation.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.annotation.mapper.AnnotationMapper;
import com.paperreader.annotation.entity.Annotation;
import com.paperreader.annotation.dto.request.*;
import com.paperreader.annotation.dto.response.AnnotationResponse;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.*;
@Service
public class AnnotationService {
    private final AnnotationMapper annotations;
    private final AuthService auth;
    private final PaperService papers;
    public AnnotationService(AnnotationMapper annotations,AuthService auth,PaperService papers) { this.annotations=annotations;this.auth=auth;this.papers=papers; }
    public AnnotationResponse create(String userId,String paperId,CreateAnnotationRequest body) {
        auth.currentUser(userId);
        long uid=id(userId), pid=id(paperId);
        papers.detail(userId,paperId);
        validate(body.pageNo(),body.quote(),body.color(),body.content(),true);
        Annotation a=new Annotation();a.userId=uid;a.paperId=pid;a.pageNo=body.pageNo();
        a.quote=body.quote();a.color=body.color();a.content=body.content();
        a.createdAt=LocalDateTime.now(ZoneOffset.UTC);a.updatedAt=a.createdAt;
        annotations.insert(a);return AnnotationResponse.from(a);
    }
    public PageResult<AnnotationResponse> list(String userId,String paperId,int page,int pageSize) {
        auth.currentUser(userId);
        long uid=id(userId), pid=id(paperId);
        if(page<1||pageSize<1||pageSize>100) throw error(400,40001,"分页不合法");
        // 私人历史不依赖论文当前组授权，撤回发布后仍可读取。
        return new PageResult<>(annotations.list(pid,uid,((long)page-1)*pageSize,pageSize).stream().map(AnnotationResponse::from).toList(),page,pageSize,annotations.count(pid,uid));
    }
    public AnnotationResponse update(String userId,String annotationId,UpdateAnnotationRequest body) {
        Annotation a=owned(userId,annotationId);
        validate(body.pageNo(),null,body.color(),body.content(),false);
        if(body.content()==null&&body.color()==null&&body.pageNo()==null) return AnnotationResponse.from(a);
        annotations.update(a.id,a.userId,body,LocalDateTime.now(ZoneOffset.UTC));
        return AnnotationResponse.from(owned(userId,annotationId));
    }
    public void delete(String userId,String annotationId) {
        Annotation a=owned(userId,annotationId);annotations.delete(a.id,a.userId);
    }
    private Annotation owned(String userId,String annotationId) {
        auth.currentUser(userId);Annotation a=annotations.findOwned(id(annotationId),id(userId));
        if(a==null) throw error(404,40401,"批注不存在");return a;
    }
    private void validate(Integer pageNo,String quote,String color,String content,boolean create) {
        if((create&&pageNo==null) || (pageNo!=null&&pageNo<1)
                || (quote!=null&&quote.length()>8000)
                || (color!=null&&color.length()>24)
                || (create&&content==null) || (content!=null&&(content.isBlank()||content.length()>10000)))
            throw error(400,40001,"批注参数不合法");
    }
    private long id(String value) {
        try {long n=Long.parseLong(value);if(n<=0)throw new NumberFormatException();return n;}
        catch(NumberFormatException ex){throw error(400,40001,"ID不合法");}
    }
    private BusinessException error(int status,int code,String message){return new BusinessException(HttpStatus.valueOf(status),code,message);}
}
