package com.paperreader.term.dto.request;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.*;
/** 普通属性绑定：省略不调用 setter，显式 null 被拒绝。 */
public class UpdateTermRequest {

    @Size(max=200)
    private String term;
    @Size(max=10000)
    private String definition;
    public UpdateTermRequest() {}
    public UpdateTermRequest(String term, String definition) {
        this.term=term;
        this.definition=definition;
    }
    public String term() { return term; }
    @JsonSetter(value="term",nulls=Nulls.FAIL)
    public void setTerm(String value) { this.term=value; }
    public String definition() { return definition; }
    @JsonSetter(value="definition",nulls=Nulls.FAIL)
    public void setDefinition(String value) { this.definition=value; }
}
