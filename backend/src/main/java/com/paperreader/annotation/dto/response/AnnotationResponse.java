package com.paperreader.annotation.dto.response;
import com.paperreader.annotation.entity.Annotation;
import java.time.*;
public record AnnotationResponse(String id,String paperId,String userId,Integer pageNo,String quote,String color,
        String content,Instant createdAt,Instant updatedAt) {
    public static AnnotationResponse from(Annotation a) {
        return new AnnotationResponse(a.id.toString(),a.paperId.toString(),a.userId.toString(),a.pageNo,a.quote,a.color,
                a.content,a.createdAt.toInstant(ZoneOffset.UTC),a.updatedAt.toInstant(ZoneOffset.UTC));
    }
}
