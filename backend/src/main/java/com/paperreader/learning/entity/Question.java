package com.paperreader.learning.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。 */
public class Question {
    public Long id, userId, paperId;
    public String content, status;
    public Integer pageNo;
    public LocalDateTime createdAt, updatedAt;
}
