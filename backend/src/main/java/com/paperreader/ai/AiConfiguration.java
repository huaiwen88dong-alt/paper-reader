package com.paperreader.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.chunk.*;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.index.*;
import com.paperreader.ai.model.*;
import com.paperreader.ai.rag.RagService;
import com.paperreader.ai.retrieval.RetrievalService;
import com.paperreader.paper.service.PaperService;
import io.qdrant.client.*;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.openai.*;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

@Configuration
@ConditionalOnProperty(name="app.ai.enabled",havingValue="true")
public class AiConfiguration {
    @Bean AiRepository aiRepository(JdbcTemplate db){return new AiRepository(db);}
    @Bean LocalEmbeddingModel localEmbeddingModel(Environment env) throws Exception {
        var model=new TransformersEmbeddingModel(MetadataMode.NONE);
        model.setModelResource(env.getRequiredProperty("app.ai.embedding-model-path"));
        model.setTokenizerResource(env.getRequiredProperty("app.ai.tokenizer-path"));
        model.setTokenizerOptions(java.util.Map.of("maxLength","512","truncation","true"));
        model.afterPropertiesSet();
        var resource = new org.springframework.core.io.DefaultResourceLoader().getResource(env.getRequiredProperty("app.ai.tokenizer-path"));
        try (var input = resource.getInputStream()) {
            return new LocalEmbeddingModel(model, ai.djl.huggingface.tokenizers.HuggingFaceTokenizer.newInstance(input,
                    java.util.Map.of("truncation","false","padding","false")));
        }
    }
    @Bean(destroyMethod="close") QdrantClient qdrantClient(Environment env){
        var builder=QdrantGrpcClient.newBuilder(env.getProperty("app.ai.qdrant-host","127.0.0.1"),env.getProperty("app.ai.qdrant-port",Integer.class,6334),env.getProperty("app.ai.qdrant-tls",Boolean.class,false))
                .withTimeout(Duration.ofSeconds(20));
        String key=env.getProperty("app.ai.qdrant-key","");if(!key.isBlank())builder.withApiKey(key);
        return new QdrantClient(builder.build());
    }
    @Bean VectorIndex vectorIndex(QdrantClient client,LocalEmbeddingModel embedding,Environment env){return new VectorIndex(client,embedding,env.getProperty("app.ai.collection","paper_chunks_v1"));}
    @Bean ChunkingStrategy chunkingStrategy(Environment env){return new HeadingAwareChunker(env.getProperty("app.ai.chunk-tokens",Integer.class,600),env.getProperty("app.ai.chunk-overlap",Integer.class,75));}
    @Bean ModelClient modelClient(Environment env){
        var http=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        http.setReadTimeout(Duration.ofSeconds(45));
        var api=OpenAiApi.builder().baseUrl(env.getRequiredProperty("app.ai.base-url")).apiKey(env.getRequiredProperty("app.ai.api-key"))
                .restClientBuilder(RestClient.builder().requestFactory(http)).build();
        return new ModelClient(OpenAiChatModel.builder().openAiApi(api).retryTemplate(RetryTemplate.builder().maxAttempts(1).fixedBackoff(1).build())
                .defaultOptions(OpenAiChatOptions.builder().model(env.getRequiredProperty("app.ai.chat-model")).temperature(0.1)
                        .responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build())
                        .maxTokens(4000).build()).build());
    }
    @Bean RetrievalService retrievalService(AiRepository repository,VectorIndex vectors,PaperService papers,Environment env,ModelClient model){return new RetrievalService(repository,vectors,papers,env.getProperty("app.ai.top-k",Integer.class,5),model);}
    @Bean IndexService indexService(AiRepository repository,PaperService papers,VectorIndex vectors,ChunkingStrategy chunks,PlatformTransactionManager manager){return new IndexService(repository,papers,vectors,chunks,new TransactionTemplate(manager));}
    @Bean RagService ragService(AiRepository repository,PaperService papers,RetrievalService retrieval,ModelClient model,PlatformTransactionManager manager,ObjectMapper json,Environment env){
        return new RagService(repository,papers,retrieval,model,new CitationValidator(json),new TransactionTemplate(manager),json,env.getProperty("app.ai.chat-model"),env.getProperty("app.ai.context-tokens",Integer.class,12000));
    }
    @Bean com.paperreader.ai.compare.CompareService compareService(PaperService papers,RetrievalService retrieval,ModelClient model,ObjectMapper json){
        return new com.paperreader.ai.compare.CompareService(papers,retrieval,model,new CitationValidator(json),json);
    }
}
