package com.paperreader.group.entity;
public record GroupPaper(Long groupId,Long paperId,Long publishedBy,java.time.LocalDateTime publishedAt,java.time.LocalDateTime withdrawnAt) {}
