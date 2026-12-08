package com.paperreader.auth.dto.response;
public record AuthResult(String token, int expiresIn, UserResponse user) {}
