package com.paperreader.learning.dto.response;
import com.paperreader.learning.entity.Question;
import java.time.*;
public record QuestionResponse(String id, String paperId, String userId, String content, String status,
        Integer pageNo, Instant createdAt, Instant updatedAt) {
    public static QuestionResponse from(Question q) {
        return new QuestionResponse(q.id.toString(), q.paperId.toString(), q.userId.toString(), q.content, q.status,
                q.pageNo, q.createdAt.toInstant(ZoneOffset.UTC), q.updatedAt.toInstant(ZoneOffset.UTC));
    }
}
