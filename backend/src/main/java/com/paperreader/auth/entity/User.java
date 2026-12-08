package com.paperreader.auth.entity;
import java.time.LocalDateTime;
public record User(Long id, String username, String passwordHash, String displayName, LocalDateTime createdAt) {}
