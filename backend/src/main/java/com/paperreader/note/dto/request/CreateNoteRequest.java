package com.paperreader.note.dto.request;
import jakarta.validation.constraints.*;
public record CreateNoteRequest(String type,@Size(max=200) String title,
        @NotBlank @Size(max=10000) String content,@Min(1) Integer pageNo,String sourceMessageId) {}
