package com.paperreader.note.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 普通属性绑定：省略不调用 setter，显式 null 被拒绝。 */
public class UpdateNoteRequest {

    private String type;
    @Size(max=200)
    private String title;
    @Size(max=10000)
    private String content;
    @Min(1)
    private Integer pageNo;
    public UpdateNoteRequest() {}
    public UpdateNoteRequest(String type, String title, String content, Integer pageNo) {
        this.type=type;
        this.title=title;
        this.content=content;
        this.pageNo=pageNo;
    }
    public String type() { return type; }
    @JsonSetter(value="type",nulls=Nulls.FAIL)
    public void setType(String value) { this.type=value; }
    public String title() { return title; }
    @JsonSetter(value="title",nulls=Nulls.FAIL)
    public void setTitle(String value) { this.title=value; }
    public String content() { return content; }
    @JsonSetter(value="content",nulls=Nulls.FAIL)
    public void setContent(String value) { this.content=value; }
    public Integer pageNo() { return pageNo; }
    @JsonSetter(value="pageNo",nulls=Nulls.FAIL)
    public void setPageNo(Integer value) { this.pageNo=value; }
}
