package com.paperreader.progress.dto.request;
import jakarta.validation.constraints.*;
public record UpdateProgressRequest(@NotNull @Min(1) Integer lastPage, @NotBlank String status) {}
