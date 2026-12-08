package com.paperreader.paper.dto.response;
import com.paperreader.paper.entity.Paper;
import java.time.*;
public record PaperResponse(String id, String ownerId, String title, String authors, String abstractText,
        String keywords, String originalFilename, long fileSize, Integer pageCount, String parseStatus,
        String parseError, String indexStatus, String indexError, int indexVersion, Instant createdAt, Instant updatedAt) {
    public static PaperResponse from(Paper p) {
        return new PaperResponse(p.id().toString(),p.ownerId().toString(),p.title(),p.authors(),p.abstractText(),
                p.keywords(),p.originalFilename(),p.fileSize(),p.pageCount(),p.parseStatus(),p.parseError(),
                p.indexStatus(),p.indexError(),p.indexVersion(),p.createdAt().toInstant(ZoneOffset.UTC),p.updatedAt().toInstant(ZoneOffset.UTC));
    }
}
