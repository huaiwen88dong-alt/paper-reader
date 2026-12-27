package com.paperreader.ai;

import com.paperreader.ai.model.LocalEmbeddingModel;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.env.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="RAG_EMBEDDING_TEST",matches="true")
class EmbeddingRuntimeTest {
    @Test void multilingualQueryRanksRelevantEvidenceAboveUnrelatedText() throws Exception {
        var env=new StandardEnvironment();
        Path home=Path.of(System.getenv("LOCALAPPDATA"),"PaperReaderDev/rag");
        env.getPropertySources().addFirst(new MapPropertySource("local",Map.of(
                "app.ai.embedding-model-path",home.resolve("model.onnx").toUri().toString(),
                "app.ai.tokenizer-path",home.resolve("tokenizer.json").toUri().toString())));
        var model=new AiConfiguration().localEmbeddingModel(env);
        float[] query=model.embed("query: 轮虫生物量扩增使用什么天然饵料？");
        float[] relevant=model.embed("passage: Rotifer biomass may be amplified with natural phytoplankton while rotifer seeds can be raised with auto- and hetero-trophically cultured microorganisms.");
        float[] unrelated=model.embed("passage: The computer has a keyboard and a screen. It processes mathematical calculations.");
        double yes=dot(query,relevant),no=dot(query,unrelated);
        System.out.println("Embedding relevance: relevant="+yes+" unrelated="+no);
        assertTrue(yes>no+0.03);
        assertEquals(1.0,dot(query,query),0.001);
        assertArrayEquals(query,model.embed("query: 轮虫生物量扩增使用什么天然饵料？"),0.00001f);

    }
    private double dot(float[] a,float[] b){double sum=0;for(int i=0;i<a.length;i++)sum+=a[i]*b[i];return sum;}
}
