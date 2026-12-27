package com.paperreader.ai.compare;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.AiData.*;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.model.ModelClient;
import com.paperreader.ai.retrieval.RetrievalService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.paper.dto.response.PaperResponse;
import com.paperreader.paper.service.PaperService;
import org.junit.jupiter.api.*;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class CompareServiceTest {
    PaperService papers; RetrievalService retrieval; ModelClient model; CompareService service;
    ObjectMapper json = new ObjectMapper();
    @BeforeEach void setup(){
        papers = mock(PaperService.class);
        retrieval = mock(RetrievalService.class);
        model = mock(ModelClient.class);
        service = new CompareService(papers, retrieval, model, new CitationValidator(json), json);
    }
    PaperResponse ready(String id, String title) {
        return new PaperResponse(id, "9", title, null, null, null, "a.pdf", 100, 5, "READY", null, "READY", null, 1, Instant.EPOCH, Instant.EPOCH);
    }
    @Test void comparesTwoPapersWithPerPaperCitations() {
        when(papers.detail("1", "1")).thenReturn(ready("1", "论文 A"));
        when(papers.detail("1", "2")).thenReturn(ready("2", "论文 B"));
        Chunk a = new Chunk(42, 1, 10, 3, 1, "Evidence A", "Results", "test");
        Chunk b = new Chunk(43, 2, 20, 5, 1, "Evidence B", "Results", "test");
        when(retrieval.retrieve(eq("1"), eq(1L), eq(1), anyString(), eq(false))).thenReturn(List.of(a));
        when(retrieval.retrieve(eq("1"), eq(2L), eq(1), anyString(), eq(false))).thenReturn(List.of(b));
        when(model.compare(anyString())).thenReturn(new ModelClient.Reply(
                "{\"answer\":\"A 与 B 方法不同 [1][2]\",\"evidenceStatus\":\"SUPPORTED\",\"evidenceRefs\":[{\"citationNo\":1,\"chunkId\":\"42\"},{\"citationNo\":2,\"chunkId\":\"43\"}]}", 10, 10, 1));
        var result = service.compare("1", new CompareRequest("req-1", List.of("1", "2"), "比较这两篇的方法"));
        assertEquals("SUPPORTED", result.evidenceStatus());
        assertEquals(2, result.citations().size());
        assertEquals("1", result.citations().get(0).paperId());
        assertEquals("论文 A", result.citations().get(0).title());
        assertEquals(3, result.citations().get(0).pageNo());
        assertEquals("2", result.citations().get(1).paperId());
    }
    @Test void rejectsTooFewPapersAndInvalidQuestion() {
        assertEquals(40001, assertThrows(BusinessException.class, () -> service.compare("1", new CompareRequest("r", List.of("1"), "问题"))).getCode());
        assertEquals(40001, assertThrows(BusinessException.class, () -> service.compare("1", new CompareRequest("r", List.of("1", "2"), " "))).getCode());
        verifyNoInteractions(model, papers, retrieval);
    }
}
