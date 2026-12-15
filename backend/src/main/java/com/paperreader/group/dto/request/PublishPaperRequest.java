package com.paperreader.group.dto.request;
import jakarta.validation.constraints.*;
public record PublishPaperRequest(@NotBlank @Pattern(regexp="[0-9]+") String paperId) {}
