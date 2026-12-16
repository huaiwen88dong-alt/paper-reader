package com.paperreader.discussion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class DiscussionDto {
    private DiscussionDto() {}

    public record NewComment(@NotBlank @Size(max = 2000) String content, String parentId) {}
    public record NewFeedback(@NotBlank @Size(max = 4000) String content) {}

    public record Comment(String id, String groupId, String paperId, String authorId, String authorName,
                          String parentId, String content, boolean deleted, Instant createdAt) {}
    public record Feedback(String id, String groupId, String paperId, String userId, String displayName,
                           String content, Instant createdAt) {}
}
