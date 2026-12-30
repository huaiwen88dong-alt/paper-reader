package com.paperreader.progress.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.progress.mapper.ProgressMapper;
import com.paperreader.progress.entity.Progress;
import com.paperreader.progress.dto.request.UpdateProgressRequest;
import com.paperreader.progress.dto.response.ProgressResponse;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.Set;
@Service
public class ProgressService {
    private static final Set<String> STATUS = Set.of("UNREAD", "READING", "READ", "REVIEW");
    private final ProgressMapper progress;
    private final AuthService auth;
    private final PaperService papers;
    public ProgressService(ProgressMapper progress, AuthService auth, PaperService papers) {
        this.progress = progress; this.auth = auth; this.papers = papers;
    }
    public ProgressResponse get(String userId, String paperId) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        Progress p = progress.find(uid, pid);
        return p == null ? ProgressResponse.empty(paperId) : ProgressResponse.from(p);
    }
    @Transactional
    public ProgressResponse save(String userId, String paperId, UpdateProgressRequest body) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        // 记录阅读进度需要当前论文访问权；已撤回论文不可再更新进度。
        Integer pages = papers.forRecord(uid, pid).pageCount();
        if (body.lastPage() == null || body.lastPage() < 1 || pages == null || body.lastPage() > pages) throw error(400, 40001, "页码不合法");
        if (body.status() == null || !STATUS.contains(body.status())) throw error(400, 40001, "进度状态不合法");
        Progress p = new Progress(); p.userId = uid; p.paperId = pid;
        p.lastPage = body.lastPage(); p.status = body.status();
        p.updatedAt = LocalDateTime.now(ZoneOffset.UTC);
        progress.upsert(p);
        return ProgressResponse.from(p);
    }
    private long id(String value) {
        try { long n = Long.parseLong(value); if (n <= 0) throw new NumberFormatException(); return n; }
        catch (NumberFormatException ex) { throw error(400, 40001, "ID不合法"); }
    }
    private BusinessException error(int status, int code, String message) {
        return new BusinessException(HttpStatus.valueOf(status), code, message);
    }
}
