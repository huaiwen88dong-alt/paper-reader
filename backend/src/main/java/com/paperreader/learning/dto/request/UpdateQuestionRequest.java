package com.paperreader.learning.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 省略字段保持原值，仅可空的 pageNo 允许显式清空。 */
public class UpdateQuestionRequest {
    @Size(max=4000) private String content;
    @Size(max=24) private String status;
    private boolean pageProvided;
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isPageProvided() { return pageProvided; }
    @Min(1) private Integer pageNo;
    public UpdateQuestionRequest() {}
    public UpdateQuestionRequest(String content, String status, Integer pageNo) { this.content=content; this.status=status; this.pageNo=pageNo; this.pageProvided=pageNo!=null; }
    public String content() { return content; }
    @JsonSetter(value="content", nulls=Nulls.FAIL) public void setContent(String value) { this.content=value; }
    public String status() { return status; }
    @JsonSetter(value="status", nulls=Nulls.FAIL) public void setStatus(String value) { this.status=value; }
    public Integer pageNo() { return pageNo; }
    @JsonSetter("pageNo") public void setPageNo(Integer value) { this.pageNo=value; this.pageProvided=true; }
}
