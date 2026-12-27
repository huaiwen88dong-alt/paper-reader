package com.paperreader.term.dto.request;
import jakarta.validation.constraints.*;
public record CreateTermRequest(@NotBlank @Size(max=200) String term,
        @NotBlank @Size(max=10000) String definition) {}
