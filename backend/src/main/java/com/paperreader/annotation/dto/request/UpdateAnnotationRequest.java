package com.paperreader.annotation.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 普通属性绑定：省略不调用 setter，显式 null 被拒绝。 */
public class UpdateAnnotationRequest {

    @Size(max=10000)
    private String content;
    @Size(max=24)
    private String color;
    @Min(1)
    private Integer pageNo;
    public UpdateAnnotationRequest() {}
    public UpdateAnnotationRequest(String content, String color, Integer pageNo) {
        this.content=content;
        this.color=color;
        this.pageNo=pageNo;
    }
    public String content() { return content; }
    @JsonSetter(value="content",nulls=Nulls.FAIL)
    public void setContent(String value) { this.content=value; }
    public String color() { return color; }
    @JsonSetter(value="color",nulls=Nulls.FAIL)
    public void setColor(String value) { this.color=value; }
    public Integer pageNo() { return pageNo; }
    @JsonSetter(value="pageNo",nulls=Nulls.FAIL)
    public void setPageNo(Integer value) { this.pageNo=value; }
}
