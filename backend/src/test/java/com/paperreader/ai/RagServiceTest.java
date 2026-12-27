package com.paperreader.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.AiData.*;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.model.ModelClient;
import com.paperreader.ai.rag.RagService;
import com.paperreader.ai.retrieval.RetrievalService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.paper.dto.response.PaperResponse;
import com.paperreader.paper.service.PaperService;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RagServiceTest {
    AiRepository repository = mock(AiRepository.class);
    PaperService papers = mock(PaperService.class);
    RetrievalService retrieval = mock(RetrievalService.class);
    ModelClient model = mock(ModelClient.class);
    RagService rag;
    AskRequest request = new AskRequest("request-1", "ASK", "What is the result?", null, null);
    Chunk chunk = new Chunk(42, 2, 3, 1, 1, "The result is positive.", "Results", "test");

    @BeforeEach void setup() {
        var manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var json = new ObjectMapper();
        rag = new RagService(repository, papers, retrieval, model, new CitationValidator(json),
                new TransactionTemplate(manager), json, "test", 12000);
        var conversation = new Conversation("10", "2", "1", null, Instant.EPOCH, Instant.EPOCH);
        when(repository.conversation(10, 1, false)).thenReturn(conversation);
        when(repository.conversation(10, 1, true)).thenReturn(conversation);
        when(papers.detail("1", "2")).thenReturn(new PaperResponse("2", "1", "Paper", null, null, null,
                "test.pdf", 100, 2, "READY", null, "READY", null, 1, Instant.EPOCH, Instant.EPOCH));
        when(repository.beginQuestion(eq(10L), any(), anyString(), anyString())).thenReturn(20L);
        when(repository.history(anyLong(), anyInt())).thenReturn("");
        when(retrieval.retrieve(anyString(), anyLong(), anyInt(), anyString(), anyBoolean())).thenReturn(List.of(chunk));
        when(model.complete(anyString())).thenReturn(new ModelClient.Reply(
                "{\"answer\":\"Positive [1]\",\"evidenceStatus\":\"SUPPORTED\",\"evidenceRefs\":[{\"citationNo\":1,\"chunkId\":\"42\"}]}", 10, 10, 1));
    }

    @Test void modelFailureKeepsQuestionWithoutCreatingAssistant() {
        when(model.complete(anyString())).thenThrow(new IllegalStateException("provider unavailable"));
        assertEquals(50201, assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)).getCode());
        verify(repository).beginQuestion(eq(10L), eq(request), anyString(), anyString());
        verify(repository).failQuestion(20);
        verify(repository, never()).saveAnswer(anyLong(), anyLong(), any(), anyList(), anyString());
    }

    @Test void timeoutHasSpecificStatusAndCanBeRetried() {
        when(model.complete(anyString())).thenThrow(new IllegalStateException(new java.net.http.HttpTimeoutException("timeout")));
        assertEquals(50401, assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)).getCode());
        assertEquals(50401, assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)).getCode());
        verify(repository, times(2)).failQuestion(20);
    }

    @Test void crossUserCannotReadOrAsk() {
        assertEquals(40401, assertThrows(BusinessException.class, () -> rag.history("9", "10", 1, 20)).getCode());
        assertEquals(40401, assertThrows(BusinessException.class, () -> rag.ask("9", "10", request)).getCode());
        verifyNoInteractions(model, retrieval, papers);
    }

    @Test void withdrawnPaperHistoryRemainsReadableButNewAskIsDenied() {
        when(papers.detail("1", "2")).thenThrow(new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND, 40401, "denied"));
        assertNotNull(rag.history("1", "10", 1, 20));
        assertEquals(40401, assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)).getCode());
        verifyNoInteractions(model, retrieval);
    }

    @Test void invalidCitationCannotBePersisted() {
        when(model.complete(anyString())).thenReturn(new ModelClient.Reply(
                "{\"answer\":\"Positive [1]\",\"evidenceStatus\":\"SUPPORTED\",\"evidenceRefs\":[{\"citationNo\":1,\"chunkId\":\"999\"}]}", 0, 0, 0));
        assertEquals(50201, assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)).getCode());
        verify(repository, never()).saveAnswer(anyLong(), anyLong(), any(), anyList(), anyString());
    }

    @Test void sameConversationCannotRunConcurrentModelCalls() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(model.complete(anyString())).thenAnswer(invocation -> {
            entered.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            throw new IllegalStateException("controlled failure");
        });
        var executor = Executors.newSingleThreadExecutor();
        try {
            var first = executor.submit(() -> assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(40901, assertThrows(BusinessException.class, () -> rag.ask("1", "10", request)).getCode());
            release.countDown();
            assertEquals(50201, first.get(5, TimeUnit.SECONDS).getCode());
            verify(model, times(1)).complete(anyString());
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    @Test void explainRequiresSelectedTextOrQuestion() {
        var invalid = new AskRequest("request-2", "EXPLAIN", null, null, null);
        assertEquals(40001, assertThrows(BusinessException.class, () -> rag.ask("1", "10", invalid)).getCode());
        verifyNoInteractions(model, retrieval, papers);
    }

    @Test void templateModesAcceptOmittedQuestion() {
        rag.ask("1", "10", new AskRequest("request-3", "PREREQUISITES", null, null, null));
        verify(model).complete(anyString());
    }

    @Test void translateWithSelectedTextReachesModel() {
        rag.ask("1", "10", new AskRequest("request-4", "TRANSLATE", null, "two-stage", null));
        verify(model).complete(anyString());
    }
}
