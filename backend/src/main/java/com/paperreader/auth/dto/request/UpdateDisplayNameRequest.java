package com.paperreader.auth.dto.request;
import jakarta.validation.constraints.*;
public record UpdateDisplayNameRequest(@NotBlank @Size(max=64) String displayName) {}
