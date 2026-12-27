package com.paperreader.progress.dto.response;
import com.paperreader.progress.entity.Progress;
import java.time.*;
public record ProgressResponse(String paperId, int lastPage, String status, Instant updatedAt) {
    public static ProgressResponse from(Progress p) {
        return new ProgressResponse(p.paperId.toString(), p.lastPage, p.status,
                p.updatedAt == null ? null : p.updatedAt.toInstant(ZoneOffset.UTC));
    }
    public static ProgressResponse empty(String paperId) {
        return new ProgressResponse(paperId, 1, "UNREAD", null);
    }
}
