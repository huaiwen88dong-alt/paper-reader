package com.paperreader.annotation.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。 */
public class Annotation {
    public Long id, userId, paperId;
    public Integer pageNo;
    public String quote, color, content;
    public LocalDateTime createdAt, updatedAt;
}
