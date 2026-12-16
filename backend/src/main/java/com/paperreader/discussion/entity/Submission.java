package com.paperreader.discussion.entity;

/** MyBatis writes the generated ID back before the response is read. */
public class Submission {
    public Long id;
    public final long groupId, paperId, userId;
    public final Long parentId;
    public final String content;

    public Submission(long groupId, long paperId, long userId, Long parentId, String content) {
        this.groupId = groupId;
        this.paperId = paperId;
        this.userId = userId;
        this.parentId = parentId;
        this.content = content;
    }
}
