package com.paperreader.term.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。 */
public class Term {
    public Long id, userId, paperId;
    public String term, definition;
    public LocalDateTime createdAt, updatedAt;
}
