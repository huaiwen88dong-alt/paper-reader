package com.paperreader.learning.service;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.service.PaperService;
import com.paperreader.learning.mapper.LearningMapper;
import com.paperreader.learning.entity.Preference;
import com.paperreader.learning.dto.request.UpdatePreferenceRequest;
import com.paperreader.learning.dto.response.PreferenceResponse;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;
@Service
public class PreferenceService {
    private final LearningMapper mapper;
    private final AuthService auth;
    private final PaperService papers;
    private final ObjectMapper json;
    public PreferenceService(LearningMapper mapper, AuthService auth, PaperService papers, ObjectMapper json) {
        this.mapper = mapper; this.auth = auth; this.papers = papers; this.json = json;
    }
    public PreferenceResponse get(String userId, String paperId) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        Preference p = mapper.findPreference(uid, pid);
        return p == null ? PreferenceResponse.empty(paperId) : PreferenceResponse.from(p, parseTags(p.tags));
    }
    @Transactional
    public PreferenceResponse save(String userId, String paperId, UpdatePreferenceRequest body) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        papers.forRecord(uid, pid);
        if (body.favorite() == null) throw error(400, 40001, "收藏状态不能为空");
        List<String> tags = body.tags() == null ? List.of() : body.tags();
        if (tags.size() > 10) throw error(400, 40001, "标签最多10个");
        for (String t : tags) if (t == null || t.isBlank() || t.length() > 30) throw error(400, 40001, "标签不合法");
        Preference p = new Preference(); p.userId = uid; p.paperId = pid; p.favorite = body.favorite();
        p.tags = tags.isEmpty() ? null : writeTags(tags);
        p.updatedAt = LocalDateTime.now(ZoneOffset.UTC);
        mapper.upsertPreference(p);
        return new PreferenceResponse(paperId, p.favorite, tags);
    }
    private List<String> parseTags(String tags) {
        if (tags == null || tags.isBlank()) return List.of();
        try { return json.readValue(tags, new TypeReference<List<String>>() {}); }
        catch (Exception ex) { return List.of(); }
    }
    private String writeTags(List<String> tags) {
        try { return json.writeValueAsString(tags); }
        catch (Exception ex) { throw error(500, 50001, "标签保存失败"); }
    }
    private long id(String value) {
        try { long n = Long.parseLong(value); if (n <= 0) throw new NumberFormatException(); return n; }
        catch (NumberFormatException ex) { throw error(400, 40001, "ID不合法"); }
    }
    private BusinessException error(int status, int code, String message) {
        return new BusinessException(HttpStatus.valueOf(status), code, message);
    }
}
