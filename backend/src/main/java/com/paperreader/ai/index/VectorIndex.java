package com.paperreader.ai.index;

import com.paperreader.ai.AiData.Chunk;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Collections.*;
import io.qdrant.client.grpc.Points.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.qdrant.QdrantVectorStore;
import static io.qdrant.client.ConditionFactory.matchKeyword;
import static io.qdrant.client.ConditionFactory.match;

public final class VectorIndex {
    private final QdrantClient client;
    private final QdrantVectorStore store;
    private final String collection;
    private final int dimension;
    public VectorIndex(QdrantClient client, EmbeddingModel embedding, String collection) {
        this.client=client; this.collection=collection; this.dimension=embedding.dimensions();
        this.store=QdrantVectorStore.builder(client,embedding).collectionName(collection).initializeSchema(false).build();
    }
    public synchronized void ensureCollection() {
        try {
            if (!client.collectionExistsAsync(collection).get(20,TimeUnit.SECONDS)) {
                client.createCollectionAsync(collection,VectorParams.newBuilder().setSize(dimension).setDistance(Distance.Cosine).build()).get(20,TimeUnit.SECONDS);
                client.createPayloadIndexAsync(collection,"paperId",PayloadSchemaType.Keyword,null,true,null,null).get(20,TimeUnit.SECONDS);
                client.createPayloadIndexAsync(collection,"indexVersion",PayloadSchemaType.Integer,null,true,null,null).get(20,TimeUnit.SECONDS);
            }
            var config=client.getCollectionInfoAsync(collection).get(20,TimeUnit.SECONDS).getConfig().getParams().getVectorsConfig().getParams();
            if (config.getSize()!=dimension || config.getDistance()!=Distance.Cosine) throw new IllegalStateException("Collection configuration mismatch");
        } catch (Exception ex) { throw new IllegalStateException("Qdrant unavailable or incompatible",ex); }
    }
    public static String pointId(Chunk chunk) {
        return UUID.nameUUIDFromBytes((chunk.paperId()+":"+chunk.version()+":"+chunk.id()).getBytes(StandardCharsets.UTF_8)).toString();
    }
    private Filter filter(long paper, Integer version) {
        var b=Filter.newBuilder().addMust(matchKeyword("paperId",Long.toString(paper)));
        if(version!=null)b.addMust(match("indexVersion",version.longValue()));
        return b.build();
    }
    public void delete(long paper, Integer version) {
        ensureCollection();
        try { client.deleteAsync(collection,filter(paper,version)).get(20,TimeUnit.SECONDS); }
        catch(Exception ex){throw new IllegalStateException("Vector deletion failed",ex);}
        if (!pointIds(paper,version).isEmpty())throw new IllegalStateException("Vector deletion incomplete");
    }
    public void add(List<Chunk> chunks) {
        for(int start=0;start<chunks.size();start+=8) {
            var documents=chunks.subList(start,Math.min(start+8,chunks.size())).stream().map(c ->
                new Document(pointId(c),"passage: "+(c.sectionPath()==null?"":c.sectionPath()+"\n")+c.content(),
                    Map.of("paperId",Long.toString(c.paperId()),"indexVersion",c.version(),"chunkId",Long.toString(c.id())))).toList();
            store.add(documents);
        }
    }
    private Set<String> pointIds(long paper,Integer version) {
        Set<String> ids=new HashSet<>();
        var request=ScrollPoints.newBuilder().setCollectionName(collection).setFilter(filter(paper,version)).setLimit(256);
        try {
            do {
                var response=client.scrollAsync(request.build()).get(20,TimeUnit.SECONDS);
                for(var point:response.getResultList())ids.add(point.getId().getUuid());
                if(!response.hasNextPageOffset())break;
                request.setOffset(response.getNextPageOffset());
            } while(true);
        } catch(Exception ex){throw new IllegalStateException("Vector verification failed",ex);}
        return ids;
    }
    public void verify(long paper,int version,List<Chunk> chunks) {
        ensureCollection();
        var expected=new HashSet<>(chunks.stream().map(VectorIndex::pointId).toList());
        if(expected.isEmpty() || !expected.equals(pointIds(paper,version)))throw new IllegalStateException("Incomplete index");
    }
    public List<String> search(long paper,int version,String query,int k) {
        String filter="paperId == '"+paper+"' && indexVersion == "+version;
        return store.similaritySearch(SearchRequest.builder().query("query: "+query).topK(k).filterExpression(filter).build())
                .stream().map(Document::getId).toList();
    }
}
