package com.paperreader.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.AiData.Chunk;
import com.paperreader.ai.chunk.*;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.index.VectorIndex;
import com.paperreader.ai.model.LocalEmbeddingModel;
import com.paperreader.ai.parser.PaperParser;
import io.qdrant.client.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.env.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in experiment. Its database and Qdrant collections never overlap business data. */
@EnabledIfEnvironmentVariable(named="RAG_EVALUATION", matches="true")
class RagEvaluationTest {
    @Test void compareFixedAndHeadingAware() throws Exception {
        var json = new ObjectMapper();
        Path home = Path.of(System.getenv("LOCALAPPDATA"), "PaperReaderDev");
        var manifest = json.readTree(home.resolve("corpus/manifest.json").toFile());
        var questions = json.readTree(Path.of("../deploy/evaluation-questions.json").toFile());
        String url = System.getenv("EVAL_DB_URL");
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:13306/paper_eval_[a-f0-9]+.*"));
        var source = new DriverManagerDataSource(url, "root", System.getenv("EVAL_DB_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        var db = new JdbcTemplate(source);
        var repository = new AiRepository(db);
        long owner = repository.insert("INSERT INTO users(username,password_hash,display_name,created_at) VALUES ('evaluation','not-a-login','Evaluation',UTC_TIMESTAMP(3))");
        var settings = new HashMap<String,Object>();
        json.readTree(home.resolve("ai.json").toFile()).fields().forEachRemaining(e -> settings.put(e.getKey(),e.getValue().asText()));
        settings.put("app.ai.base-url", settings.get("AI_BASE_URL"));
        settings.put("app.ai.api-key", settings.get("AI_API_KEY"));
        settings.put("app.ai.chat-model", settings.get("AI_CHAT_MODEL"));
        settings.put("app.ai.embedding-model-path", home.resolve("rag/model.onnx").toUri().toString());
        settings.put("app.ai.tokenizer-path", home.resolve("rag/tokenizer.json").toUri().toString());
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("evaluation", settings));
        var config = new AiConfiguration();
        var embedding = config.localEmbeddingModel(env);
        var model = config.modelClient(env);
        var validator = new CitationValidator(json);
        var searchQueries = new HashMap<String,String>();
        for (var question : questions) {
            String original = question.path("question").asText();
            searchQueries.put(original,model.retrievalQuery(original));
        }
        var records = new ArrayList<Map<String,Object>>();
        String run = UUID.randomUUID().toString().replace("-", "");
        Path output = home.resolve("evaluation-" + run + ".json");
        try (var client = new QdrantClient(QdrantGrpcClient.newBuilder("127.0.0.1",6334,false).withTimeout(Duration.ofSeconds(20)).build())) {
            for (int experiment = 0; experiment <= 1; experiment++) {
                String collection = "paper_eval_" + run + "_e" + experiment;
                var vectors = new VectorIndex(client, embedding, collection);
                vectors.ensureCollection();
                ChunkingStrategy strategy = experiment == 0 ? new FixedChunker(600,75) : new HeadingAwareChunker(600,75);
                try {
                    for (var entry : manifest) {
                        String author = entry.path("author").asText();
                        var pages = new PaperParser().parse(home.resolve("corpus").resolve(entry.path("filename").asText()));
                        long paper = repository.insert("""
                                INSERT INTO papers(owner_id,title,original_filename,storage_key,file_size,created_at,updated_at)
                                VALUES (?,?,?,?,1,UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))
                                """, owner, entry.path("title").asText(), entry.path("filename").asText(), UUID.randomUUID().toString());
                        repository.pages(paper, pages);
                        var drafts = strategy.split(pages);
                        repository.chunks(paper,1,drafts,LocalEmbeddingModel.MODEL);
                        var chunks = repository.chunks(paper,1);
                        vectors.add(chunks);
                        vectors.verify(paper,1,chunks);
                        var byPoint = chunks.stream().collect(Collectors.toMap(VectorIndex::pointId,c -> c));
                        for (var question : questions) {
                            if (!author.equals(question.path("author").asText())) continue;
                            long started = System.nanoTime();
                            String searchQuery=searchQueries.get(question.path("question").asText());
                            var found = vectors.search(paper,1,searchQuery,5).stream().map(byPoint::get).toList();
                            assertTrue(found.stream().allMatch(Objects::nonNull));
                            assertTrue(found.stream().allMatch(c -> c.paperId() == paper && c.version() == 1));
                            var record = new LinkedHashMap<String,Object>();
                            record.put("experiment", "E" + experiment);
                            record.put("author", author);
                            record.put("question", question.path("question").asText());
                            record.put("searchQuery", searchQuery);
                            record.put("expected", question.path("expected").asText());
                            record.put("unanswerable", question.path("unanswerable").asBoolean());
                            record.put("retrievalMs", (System.nanoTime() - started) / 1_000_000);
                            record.put("retrieved", found);
                            if (!question.path("unanswerable").asBoolean()) {
                                int pageNo = question.path("page").asInt();
                                String text = pages.get(pageNo-1).text();
                                // Retain a map back to exact UTF-16 source offsets when matching wrapped text.
                                StringBuilder normalized = new StringBuilder();
                                var offsets = new ArrayList<Integer>();
                                for (int i=0;i<text.length();i++) {
                                    char ch = text.charAt(i);
                                    if (Character.isWhitespace(ch)) {
                                        if (normalized.isEmpty() || normalized.charAt(normalized.length()-1)==' ') continue;
                                        ch = ' ';
                                    }
                                    normalized.append(ch); offsets.add(i);
                                }
                                String anchor = question.path("anchor").asText();
                                int match = normalized.indexOf(anchor);
                                assertTrue(match >= 0, author + " missing evidence anchor: " + anchor);
                                int start = offsets.get(match), end = offsets.get(match+anchor.length()-1)+1;
                                record.put("evidence", Map.of("pageNo",pageNo,"startOffset",start,"endOffset",end,"excerpt",text.substring(start,end)));
                                var relevant = new HashSet<Long>();
                                for (int i=0;i<chunks.size();i++) {
                                    var draft = drafts.get(i);
                                    if (draft.pageNo()==pageNo && draft.startOffset()<end && draft.endOffset()>start) relevant.add(chunks.get(i).id());
                                }
                                int rank = 0, hits = 0;
                                for (int i=0;i<found.size();i++) if (relevant.contains(found.get(i).id())) { if (rank==0) rank=i+1; hits++; }
                                record.put("firstRelevantRank",rank);
                                record.put("recallAt5",(double)hits/relevant.size());
                            }
                            String prompt = json.writeValueAsString(Map.of("mode","ASK","question",question.path("question").asText(),"history","",
                                    "chunks",found.stream().map(c -> Map.of("chunkId",Long.toString(c.id()),"content",c.content())).toList()));
                            try {
                                var reply = model.complete(prompt);
                                record.put("inputTokens",reply.inputTokens());
                                record.put("outputTokens",reply.outputTokens());
                                record.put("modelMs",reply.elapsedMs());
                                record.put("answer",validator.validate(reply.text(),found));
                                record.put("validCitationStructure",true);
                            } catch (RuntimeException failure) {
                                record.put("validCitationStructure",false);
                                record.put("errorType",failure.getClass().getSimpleName());
                            }
                            record.put("humanAnswerCorrect",null);
                            record.put("humanCitationSupported",null);
                            records.add(record);
                            json.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),records);
                            System.out.println("Evaluation E"+experiment+" "+author+" "+records.size()+"/50");
                        }
                    }
                } finally { client.deleteCollectionAsync(collection).get(20,TimeUnit.SECONDS); }
            }
        }
        assertEquals(50,records.size());
        System.out.println("Evaluation report: "+output);
    }
}
