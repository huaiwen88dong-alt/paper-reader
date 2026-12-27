package com.paperreader.learning.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 普通属性绑定：省略不调用 setter，显式 null 被拒绝。 */
public class UpdateQuestionRequest {
    @Size(max=4000) private String content;
    @Size(max=24) private String status;
    @Min(1) private Integer pageNo;
    public UpdateQuestionRequest() {}
    public UpdateQuestionRequest(String content, String status, Integer pageNo) { this.content=content; this.status=status; this.pageNo=pageNo; }
    public String content() { return content; }
    @JsonSetter(value="content", nulls=Nulls.FAIL) public void setContent(String value) { this.content=value; }
    public String status() { return status; }
    @JsonSetter(value="status", nulls=Nulls.FAIL) public void setStatus(String value) { this.status=value; }
    public Integer pageNo() { return pageNo; }
    @JsonSetter(value="pageNo", nulls=Nulls.FAIL) public void setPageNo(Integer value) { this.pageNo=value; }
}
