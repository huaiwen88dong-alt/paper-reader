package com.paperreader.group.dto.response;
public record MemberResponse(String userId,String username,String displayName,String role,java.time.Instant joinedAt) {}
