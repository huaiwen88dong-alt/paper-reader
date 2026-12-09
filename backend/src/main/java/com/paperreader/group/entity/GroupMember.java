package com.paperreader.group.entity;
public record GroupMember(Long groupId,Long userId,String role,java.time.LocalDateTime joinedAt) {}
