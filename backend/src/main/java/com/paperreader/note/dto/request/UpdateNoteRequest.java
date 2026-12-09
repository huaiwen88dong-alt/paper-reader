package com.paperreader.note.dto.request;
import com.fasterxml.jackson.annotation.*;
import jakarta.validation.constraints.*;
public record UpdateNoteRequest(@JsonSetter(nulls=Nulls.FAIL) String type,
        @JsonSetter(nulls=Nulls.FAIL) @Size(max=200) String title,
        @JsonSetter(nulls=Nulls.FAIL) @Size(max=10000) String content,
        @JsonSetter(nulls=Nulls.FAIL) @Min(1) Integer pageNo) {}
