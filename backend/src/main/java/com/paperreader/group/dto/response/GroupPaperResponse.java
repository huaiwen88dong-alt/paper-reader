package com.paperreader.group.dto.response;
import com.paperreader.paper.dto.response.PaperResponse;
public record GroupPaperResponse(String groupId,PaperResponse paper,String publishedBy,java.time.Instant publishedAt) {}
