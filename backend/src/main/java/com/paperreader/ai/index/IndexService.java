package com.paperreader.ai.index;

import com.paperreader.ai.AiRepository;
import com.paperreader.ai.chunk.ChunkingStrategy;
import com.paperreader.ai.model.LocalEmbeddingModel;
import com.paperreader.ai.parser.PaperParser;
import com.paperreader.paper.service.*;
import java.util.Set;
import java.util.concurrent.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.support.TransactionTemplate;

public final class IndexService implements PaperProcessing,AutoCloseable {
    private final AiRepository repository;
    private final PaperService papers;
    private final VectorIndex vectors;
    private final ChunkingStrategy chunker;
    private final TransactionTemplate tx;
    private final Set<Long> queued=ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor executor=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64),r->{var t=new Thread(r,"paper-index");t.setDaemon(true);return t;});
    public IndexService(AiRepository repository,PaperService papers,VectorIndex vectors,ChunkingStrategy chunker,TransactionTemplate tx) {
        this.repository=repository;this.papers=papers;this.vectors=vectors;this.chunker=chunker;this.tx=tx;
    }
    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        repository.recover();
        executor.execute(()->{
            for(long id:repository.ready()) {
                try {
                    var p=repository.paper(id);
                    int version=((Number)p.get("index_version")).intValue();
                    var chunks=repository.chunks(id,version);
                    if(chunks.stream().anyMatch(c -> !LocalEmbeddingModel.MODEL.equals(c.embeddingModel())))
                        throw new IllegalStateException("Embedding configuration changed");
                    vectors.verify(id,version,chunks);
                }
                catch(RuntimeException ex){repository.failed(id,false);}
            }
            for(long id:repository.unfinished()) {
                var p=repository.paper(id);
                if(queued.add(id))process(id,((Number)p.get("index_version")).intValue(),!"READY".equals(p.get("parse_status")));
            }
        });
    }
    @Override public void enqueue(long paper,int version,boolean parse) {
        if(!queued.add(paper))return;
        try{executor.execute(()->process(paper,version,parse));}
        catch(RejectedExecutionException ex){queued.remove(paper);throw ex;}
    }
    private void process(long id,int version,boolean parse) {
        boolean parsing=parse;
        try {
            if(parse) {
                if(!repository.claim(id,version,true))return;
                var p=repository.paper(id);
                var file=papers.file(p.get("owner_id").toString(),Long.toString(id));
                var pages=new PaperParser().parse(file.resource().getFile().toPath());
                tx.executeWithoutResult(s->repository.pages(id,pages));
                parsing=false;
            }
            if(!repository.claim(id,version,false))return;
            var chunks=repository.chunks(id,version);
            if(chunks.isEmpty()) {
                var drafts=chunker.split(repository.pages(id));
                if(drafts.isEmpty())throw new IllegalStateException("No chunks");
                tx.executeWithoutResult(s->repository.chunks(id,version,drafts,LocalEmbeddingModel.MODEL));
                chunks=repository.chunks(id,version);
            }
            // The V1 encoder used short character windows. Re-encode its original chunks without changing citations.
            if(chunks.stream().anyMatch(c->LocalEmbeddingModel.LEGACY_MODEL.equals(c.embeddingModel()))) {
                tx.executeWithoutResult(s->repository.upgradeEmbedding(id,version,LocalEmbeddingModel.LEGACY_MODEL,LocalEmbeddingModel.MODEL));
                chunks=repository.chunks(id,version);
            }
            if(chunks.stream().anyMatch(c->!c.embeddingModel().equals(LocalEmbeddingModel.MODEL)))throw new IllegalStateException("Embedding model changed");
            vectors.delete(id,version);
            vectors.add(chunks);
            vectors.verify(id,version,chunks);
            repository.indexReady(id,version);
        } catch(Exception ex) {
            repository.failed(id,parsing);
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("paperProcessingFailed paperId={} stage={} errorType={}",id,parsing?"parse":"index",ex.getClass().getSimpleName());
        } finally {queued.remove(id);}
    }
    @Override public void removeVectors(long paper) {
        // Lifecycle rejects PARSING/INDEXING/PENDING before this call; no new worker may claim it.
        if(queued.contains(paper))throw new IllegalStateException("Paper has an active task");
        vectors.delete(paper,null);
    }
    @Override public void close(){executor.shutdownNow();}
}
