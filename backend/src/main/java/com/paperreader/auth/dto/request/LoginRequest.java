package com.paperreader.auth.dto.request;
import jakarta.validation.constraints.*;
public record LoginRequest(@NotBlank @Pattern(regexp="[A-Za-z0-9_]{3,32}") String username,
                           @NotBlank @Size(max=72) String password) {}
