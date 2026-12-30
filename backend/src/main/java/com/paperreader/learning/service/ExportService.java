package com.paperreader.learning.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.learning.mapper.LearningMapper;
import com.paperreader.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
@Service
public class ExportService {
    private final LearningMapper mapper;
    private final AuthService auth;
    public ExportService(LearningMapper mapper, AuthService auth) { this.mapper = mapper; this.auth = auth; }

    public record ReadingExport(String filename, String markdown) {}

    @Transactional(readOnly=true)
    public ReadingExport export(String userId, String paperId) {
        auth.currentUser(userId);
        long uid = id(userId), pid = id(paperId);
        // 仅导出本人记录；没有任何记录时拒绝，避免枚举他人论文标题。
        var pairs = mapper.exportPairs(pid, uid);
        var notes = mapper.exportNotes(pid, uid);
        var questions = mapper.exportQuestions(pid, uid);
        if (pairs.isEmpty() && notes.isEmpty() && questions.isEmpty())
            throw error(404, 40401, "该论文暂无个人记录可导出");

        // 撤回后仍可导出本人历史，但不读取已无权访问的论文标题。
        String title = mapper.paperTitle(pid, uid);
        if (title == null) title = "论文 #" + pid;
        StringBuilder md = new StringBuilder();
        md.append("# ").append(title.replaceAll("\\r?\\n", " ")).append("\n\n");
        md.append("> 导出于 ").append(Instant.now()).append("\n\n");

        if (!pairs.isEmpty()) {
            var citations = mapper.exportCitations(pid, uid).stream()
                    .collect(Collectors.groupingBy(c -> ((Number)c.get("message_id")).longValue()));
            md.append("## 历史问答\n\n");
            for (Map<String,Object> p : pairs) {
                md.append("### 问：").append((String) p.get("question")).append("\n\n");
                md.append((String) p.get("answer")).append("\n\n");
                Number aid = (Number) p.get("aid");
                for (Map<String,Object> c : citations.getOrDefault(aid.longValue(), List.of())) {
                    md.append("> 引用 ").append(((Number) c.get("citation_no")).intValue())
                      .append(" · 第 ").append(((Number) c.get("page_no")).intValue())
                      .append(" 页：").append((String) c.get("excerpt")).append("\n\n");
                }
            }
        }

        if (!notes.isEmpty()) {
            md.append("## 我的笔记\n\n");
            for (Map<String,Object> n : notes) {
                md.append("- **").append(typeLabel((String) n.get("type"))).append("**");
                Integer page = (Integer) n.get("page_no");
                if (page != null) md.append(" · 第 ").append(page).append(" 页");
                String t = (String) n.get("title");
                if (t != null && !t.isBlank()) md.append(" · ").append(t);
                md.append("\n\n  ").append((String) n.get("content")).append("\n\n");
            }
        }

        if (!questions.isEmpty()) {
            md.append("## 待解决问题\n\n");
            for (Map<String,Object> q : questions) {
                md.append("- [").append((String) q.get("status")).append("] ").append((String) q.get("content"));
                Integer page = (Integer) q.get("page_no");
                if (page != null) md.append("（第 ").append(page).append(" 页）");
                md.append("\n");
            }
            md.append("\n");
        }

        return new ReadingExport(safeFilename(title, paperId), md.toString());
    }

    private String typeLabel(String type) {
        if (type == null) return "笔记";
        return switch (type) {
            case "QUESTION" -> "问题";
            case "INSIGHT" -> "思考";
            case "READING_CARD" -> "阅读卡片";
            default -> "普通笔记";
        };
    }

    private String safeFilename(String title, String paperId) {
        String name = title == null ? "" : title;
        name = name.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", " ").trim().replaceAll("\\s+", " ");
        if (name.length() > 80) name = name.substring(0, 80).trim();
        if (name.isEmpty()) name = "论文-" + paperId;
        return name + ".md";
    }

    private long id(String value) {
        try { long n = Long.parseLong(value); if (n <= 0) throw new NumberFormatException(); return n; }
        catch (NumberFormatException ex) { throw error(400, 40001, "ID不合法"); }
    }
    private BusinessException error(int status, int code, String message) {
        return new BusinessException(HttpStatus.valueOf(status), code, message);
    }
}
