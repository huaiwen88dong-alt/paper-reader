package com.paperreader.group.dto.request;
import jakarta.validation.constraints.*;
public record CreateGroupRequest(@NotBlank @Size(max=100) String name,@Size(max=1000) String description) {}
