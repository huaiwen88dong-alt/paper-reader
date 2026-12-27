package com.paperreader.learning.dto.request;
import jakarta.validation.constraints.*;
public record CreateQuestionRequest(@NotBlank @Size(max=4000) String content, @Min(1) Integer pageNo) {}
