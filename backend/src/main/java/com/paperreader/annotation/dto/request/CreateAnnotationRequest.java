package com.paperreader.annotation.dto.request;
import jakarta.validation.constraints.*;
public record CreateAnnotationRequest(@NotNull @Min(1) Integer pageNo,@Size(max=8000) String quote,
        @Size(max=24) String color,@NotBlank @Size(max=10000) String content) {}
