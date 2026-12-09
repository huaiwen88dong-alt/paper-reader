package com.paperreader.paper.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 省略字段保持原值；显式 null 尚未约定，拒绝而非静默忽略。 */
public record UpdatePaperRequest(
        @JsonSetter(nulls=Nulls.FAIL) @Size(min=1,max=300) @Pattern(regexp="(?s).*\\S.*") String title,
        @JsonSetter(nulls=Nulls.FAIL) @Size(max=500) String authors,
        @JsonSetter(nulls=Nulls.FAIL) @Size(max=10000) String abstractText,
        @JsonSetter(nulls=Nulls.FAIL) @Size(max=500) String keywords) {}
