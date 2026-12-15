package com.paperreader.note.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。 */
public class Note {
    public Long id, userId, paperId, sourceMessageId;
    public String type, title, content;
    public Integer pageNo;
    public LocalDateTime createdAt, updatedAt;
}
