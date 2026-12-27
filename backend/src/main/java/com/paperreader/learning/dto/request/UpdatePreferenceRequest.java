package com.paperreader.learning.dto.request;
import jakarta.validation.constraints.*;
import java.util.List;
public record UpdatePreferenceRequest(@NotNull Boolean favorite, List<@Size(min=1,max=30) String> tags) {}
