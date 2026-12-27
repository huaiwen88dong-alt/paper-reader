package com.paperreader.ai.retrieval;

import com.paperreader.ai.AiData.Chunk;
import com.paperreader.ai.AiRepository;
import com.paperreader.ai.index.VectorIndex;
import com.paperreader.ai.model.LocalEmbeddingModel;
import com.paperreader.paper.service.PaperService;
import java.util.*;
import java.util.stream.Collectors;

public final class RetrievalService {
    private final AiRepository repository;
    private final VectorIndex vectors;
    private final PaperService papers;
    private final int topK;
    private final com.paperreader.ai.model.ModelClient model;
    public RetrievalService(AiRepository repository,VectorIndex vectors,PaperService papers,int topK,com.paperreader.ai.model.ModelClient model) {
        this.repository=repository;this.vectors=vectors;this.papers=papers;this.topK=topK;this.model=model;
    }
    public List<Chunk> retrieve(String user,long paper,int version,String query,boolean overview) {
        papers.detail(user,Long.toString(paper));
        var chunks=repository.chunks(paper,version);
        try {
            if(chunks.stream().anyMatch(c -> !LocalEmbeddingModel.MODEL.equals(c.embeddingModel())))
                throw new IllegalStateException("Embedding model mismatch");
            vectors.verify(paper,version,chunks);
        } catch (RuntimeException failure) {
            repository.failed(paper,false);
            throw failure;
        }
        var byPoint=chunks.stream().collect(Collectors.toMap(VectorIndex::pointId,c->c));
        LinkedHashMap<Long,Chunk> selected=new LinkedHashMap<>();
        boolean english=chunks.stream().limit(3).map(Chunk::content).flatMapToInt(String::codePoints).filter(c -> c>='a'&&c<='z').count()
                > chunks.stream().limit(3).map(Chunk::content).flatMapToInt(String::codePoints).filter(c -> Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN).count();
        var queries=new ArrayList<String>();
        if(overview) {
            queries.addAll(english ? List.of("research background and objective", "proposed approach and methods",
                    "main contributions", "experimental results and conclusions", "limitations and future work")
                    : List.of("研究背景与问题", "研究方法", "主要贡献", "实验结果与结论", "局限与未来工作"));
            chunks.stream().map(Chunk::sectionPath).filter(Objects::nonNull).distinct()
                    .filter(s -> !s.matches("(?iu).*(references|bibliography|参考文献).*"))
                    .limit(7).forEach(queries::add);
        } else queries.add(english?model.retrievalQuery(query):query);
        for(String q:queries) {
            for(String id:vectors.search(paper,version,q,overview?2:topK)) {
                Chunk chunk=byPoint.get(id);
                if(chunk==null)throw new IllegalStateException("Index returned an unauthorized point");
                selected.putIfAbsent(chunk.id(),chunk);
            }
        }
        return List.copyOf(selected.values());
    }
}
