package com.paperreader.term.dto.response;
import com.paperreader.term.entity.Term;
import java.time.*;
public record TermResponse(String id,String paperId,String userId,String term,String definition,
        Instant createdAt,Instant updatedAt) {
    public static TermResponse from(Term t) {
        return new TermResponse(t.id.toString(),t.paperId.toString(),t.userId.toString(),t.term,t.definition,
                t.createdAt.toInstant(ZoneOffset.UTC),t.updatedAt.toInstant(ZoneOffset.UTC));
    }
}
