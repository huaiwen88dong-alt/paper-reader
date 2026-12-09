package com.paperreader.group.dto.request;
import jakarta.validation.constraints.*;
public record AddMemberRequest(@NotBlank @Pattern(regexp="[A-Za-z0-9_]{3,32}") String username,String role) {}
