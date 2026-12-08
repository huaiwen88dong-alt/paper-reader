package com.paperreader.auth.dto.response;
import java.time.Instant;
public record UserResponse(String id, String username, String displayName, Instant createdAt) {}
