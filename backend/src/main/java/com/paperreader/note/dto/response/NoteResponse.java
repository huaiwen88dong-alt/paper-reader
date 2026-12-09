package com.paperreader.note.dto.response;
import com.paperreader.note.entity.Note;
import java.time.*;
public record NoteResponse(String id,String paperId,String userId,String type,String title,String content,
        Integer pageNo,String sourceMessageId,Instant createdAt,Instant updatedAt) {
    public static NoteResponse from(Note n) {
        return new NoteResponse(n.id.toString(),n.paperId.toString(),n.userId.toString(),n.type,n.title,n.content,n.pageNo,
                n.sourceMessageId==null?null:n.sourceMessageId.toString(),n.createdAt.toInstant(ZoneOffset.UTC),n.updatedAt.toInstant(ZoneOffset.UTC));
    }
}
