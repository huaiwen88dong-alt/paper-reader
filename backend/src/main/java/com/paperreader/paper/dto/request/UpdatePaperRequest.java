package com.paperreader.paper.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 普通属性绑定：省略不调用 setter，显式 null 被拒绝。 */
public class UpdatePaperRequest {
    @Size(min=1,max=300) @Pattern(regexp="(?s).*\\S.*")
    private String title;
    @Size(max=500)
    private String authors;
    @Size(max=10000)
    private String abstractText;
    @Size(max=500)
    private String keywords;
    public UpdatePaperRequest() {}
    public UpdatePaperRequest(String title, String authors, String abstractText, String keywords) {
        this.title=title;
        this.authors=authors;
        this.abstractText=abstractText;
        this.keywords=keywords;
    }
    public String title() { return title; }
    @JsonSetter(value="title",nulls=Nulls.FAIL)
    public void setTitle(String value) { this.title=value; }
    public String authors() { return authors; }
    @JsonSetter(value="authors",nulls=Nulls.FAIL)
    public void setAuthors(String value) { this.authors=value; }
    public String abstractText() { return abstractText; }
    @JsonSetter(value="abstractText",nulls=Nulls.FAIL)
    public void setAbstractText(String value) { this.abstractText=value; }
    public String keywords() { return keywords; }
    @JsonSetter(value="keywords",nulls=Nulls.FAIL)
    public void setKeywords(String value) { this.keywords=value; }
}
