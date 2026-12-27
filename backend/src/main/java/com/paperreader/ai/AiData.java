package com.paperreader.ai;

import java.time.Instant;
import java.util.List;

public final class AiData {
    private AiData() {}
    public record Chunk(long id, long paperId, long pageId, int pageNo, int version, String content,
                        String sectionPath, String embeddingModel) {}
    public record Conversation(String id, String paperId, String userId, String title, Instant createdAt, Instant updatedAt) {}
    public record Citation(String id, String chunkId, int pageNo, String excerpt, int citationNo) {}
    public record Message(String id, String conversationId, String role, String content,
                          List<Citation> citations, String evidenceStatus, Instant createdAt, String mode) {}
    public record AskResult(Message userMessage, Message assistantMessage) {}
    public record AskRequest(String clientRequestId, String mode, String question, String selectedText, Integer pageNo) {}
    public record Answer(String answer, String evidenceStatus, List<Reference> evidenceRefs) {}
    public record Reference(int citationNo, String chunkId) {}
    public record CreateConversationRequest(String title) {}
    public record RenameConversationRequest(String title) {}
    public record CompareRequest(String clientRequestId, List<String> paperIds, String question) {}
    public record CompareCitation(int citationNo, String paperId, String title, int pageNo, String excerpt) {}
    public record CompareResult(String answer, String evidenceStatus, List<CompareCitation> citations) {}
}
