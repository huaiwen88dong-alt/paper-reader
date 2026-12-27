package com.paperreader.ai.compare;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.AiData.*;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.model.ModelClient;
import com.paperreader.ai.retrieval.RetrievalService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.paper.service.PaperService;
import org.springframework.http.HttpStatus;
import java.util.*;
import java.util.concurrent.Semaphore;

/** 多论文比较：跨论文检索 + 逐条溯源；无持久化，一次请求返回比较结果。 */
public final class CompareService {
    private record PaperRef(String id, String title, int version) {}
    private final PaperService papers;
    private final RetrievalService retrieval;
    private final ModelClient model;
    private final CitationValidator validator;
    private final ObjectMapper json;
    private final Semaphore capacity = new Semaphore(2);
    public CompareService(PaperService papers, RetrievalService retrieval, ModelClient model, CitationValidator validator, ObjectMapper json) {
        this.papers = papers; this.retrieval = retrieval; this.model = model; this.validator = validator; this.json = json;
    }
    public CompareResult compare(String user, CompareRequest request) {
        if (request == null || request.clientRequestId() == null || !request.clientRequestId().matches("[a-zA-Z0-9_-]{1,64}")
                || request.paperIds() == null || request.paperIds().size() < 2 || request.paperIds().size() > 5
                || new HashSet<>(request.paperIds()).size() != request.paperIds().size()
                || request.question() == null || request.question().isBlank() || request.question().length() > 4000)
            throw error(400, 40001, "比较参数不合法");
        if (!capacity.tryAcquire()) throw error(429, 42901, "问答服务繁忙，请稍后重试");
        try {
            List<PaperRef> refs = new ArrayList<>();
            for (String pid : request.paperIds()) {
                var paper = papers.detail(user, pid);
                if (!"READY".equals(paper.parseStatus()) || !"READY".equals(paper.indexStatus()))
                    throw error(409, 40902, "论文解析和索引尚未完成");
                refs.add(new PaperRef(paper.id(), paper.title(), paper.indexVersion()));
            }
            List<Chunk> all = new ArrayList<>();
            Map<Long, PaperRef> byChunk = new HashMap<>();
            for (PaperRef ref : refs) {
                for (Chunk chunk : retrieval.retrieve(user, Long.parseLong(ref.id()), ref.version(), request.question(), false)) {
                    if (all.size() >= 15) break;
                    all.add(chunk); byChunk.put(chunk.id(), ref);
                }
            }
            if (all.isEmpty()) return new CompareResult("检索范围内没有足够的论文证据，无法比较。", "INSUFFICIENT", List.of());
            String prompt = json.writeValueAsString(Map.of("question", request.question(),
                    "chunks", all.stream().map(c -> Map.of("paperTitle", byChunk.get(c.id()).title(), "chunkId", Long.toString(c.id()), "content", c.content())).toList()));
            Answer answer = validator.validate(model.compare(prompt).text(), all);
            List<CompareCitation> cites = new ArrayList<>();
            for (Reference reference : answer.evidenceRefs()) {
                Chunk chunk = all.stream().filter(c -> Long.toString(c.id()).equals(reference.chunkId())).findFirst().orElseThrow();
                PaperRef ref = byChunk.get(chunk.id());
                cites.add(new CompareCitation(reference.citationNo(), ref.id(), ref.title(), chunk.pageNo(), chunk.content()));
            }
            return new CompareResult(answer.answer(), answer.evidenceStatus(), cites);
        } catch (BusinessException ex) { throw ex; }
        catch (Exception ex) { throw error(502, 50201, "模型或检索服务暂不可用，请稍后重试"); }
        finally { capacity.release(); }
    }
    private BusinessException error(int status, int code, String message) {
        return new BusinessException(HttpStatus.valueOf(status), code, message);
    }
}
