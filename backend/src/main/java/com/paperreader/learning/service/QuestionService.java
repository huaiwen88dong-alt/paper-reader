package com.paperreader.learning.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.learning.mapper.LearningMapper;
import com.paperreader.learning.entity.Question;
import com.paperreader.learning.dto.request.*;
import com.paperreader.learning.dto.response.QuestionResponse;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.Set;
@Service
public class QuestionService {
    private static final Set<String> STATUS = Set.of("OPEN", "LEARNING", "RESOLVED");
    private final LearningMapper mapper;
    private final AuthService auth;
    private final PaperService papers;
    public QuestionService(LearningMapper mapper, AuthService auth, PaperService papers) {
        this.mapper = mapper; this.auth = auth; this.papers = papers;
    }
    @Transactional
    public QuestionResponse create(String userId, String paperId, CreateQuestionRequest body) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        Integer pages = papers.forRecord(uid, pid).pageCount();
        if (body.content() == null || body.content().isBlank() || body.content().length() > 4000) throw error(400, 40001, "问题内容不合法");
        checkPage(body.pageNo(), pages);
        Question q = new Question(); q.userId = uid; q.paperId = pid; q.content = body.content();
        q.status = "OPEN"; q.pageNo = body.pageNo();
        q.createdAt = LocalDateTime.now(ZoneOffset.UTC); q.updatedAt = q.createdAt;
        mapper.insertQuestion(q);
        return QuestionResponse.from(q);
    }
    public PageResult<QuestionResponse> list(String userId, String paperId, String status, int page, int pageSize) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        if (page < 1 || pageSize < 1 || pageSize > 100) throw error(400, 40001, "分页不合法");
        if (status != null && !STATUS.contains(status)) throw error(400, 40001, "问题状态不合法");
        return new PageResult<>(
                mapper.listQuestions(pid, uid, status, ((long) page - 1) * pageSize, pageSize).stream().map(QuestionResponse::from).toList(),
                page, pageSize, mapper.countQuestions(pid, uid, status));
    }
    public QuestionResponse update(String userId, String questionId, UpdateQuestionRequest body) {
        Question q = owned(userId, questionId);
        if (body.content() != null && (body.content().isBlank() || body.content().length() > 4000)) throw error(400, 40001, "问题内容不合法");
        if (body.status() != null && !STATUS.contains(body.status())) throw error(400, 40001, "问题状态不合法");
        if (body.pageNo() != null) {
            checkPage(body.pageNo(), papers.detail(userId, q.paperId.toString()).pageCount());
        }
        if (body.content() == null && body.status() == null && !body.isPageProvided()) return QuestionResponse.from(q);
        mapper.updateQuestion(q.id, q.userId, body, LocalDateTime.now(ZoneOffset.UTC));
        return QuestionResponse.from(owned(userId, questionId));
    }
    public void delete(String userId, String questionId) {
        Question q = owned(userId, questionId);
        mapper.deleteQuestion(q.id, q.userId);
    }
    private void checkPage(Integer page, Integer pages) {
        if (page != null && (page < 1 || pages == null || page > pages))
            throw error(400, 40001, "页码不合法");
    }
    private Question owned(String userId, String questionId) {
        auth.currentUser(userId);
        Question q = mapper.findQuestion(id(questionId), id(userId));
        if (q == null) throw error(404, 40401, "问题不存在");
        return q;
    }
    private long id(String value) {
        try { long n = Long.parseLong(value); if (n <= 0) throw new NumberFormatException(); return n; }
        catch (NumberFormatException ex) { throw error(400, 40001, "ID不合法"); }
    }
    private BusinessException error(int status, int code, String message) {
        return new BusinessException(HttpStatus.valueOf(status), code, message);
    }
}
