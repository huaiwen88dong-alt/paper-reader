package com.paperreader.ai.model;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.*;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;

/** Local E5 encoder. Long chunks are pooled from bounded windows, never silently truncated. */
public final class LocalEmbeddingModel implements EmbeddingModel, AutoCloseable {
    public static final String MODEL = "multilingual-e5-small-tokens480-v2";
    public static final String LEGACY_MODEL = "multilingual-e5-small-window300-v1";
    private final TransformersEmbeddingModel delegate;
    private final HuggingFaceTokenizer tokenizer;
    public LocalEmbeddingModel(TransformersEmbeddingModel delegate, HuggingFaceTokenizer tokenizer) {
        this.delegate = delegate;
        this.tokenizer = tokenizer;
    }
    @Override public int dimensions() { return 384; }
    @Override public float[] embed(Document document) { return embed(document.getText()); }
    @Override public synchronized EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> result = new ArrayList<>();
        for (String text : request.getInstructions()) {
            String prefix = text.startsWith("query: ") ? "query: " : "passage: ";
            String body = (text.startsWith(prefix) ? text.substring(prefix.length()) : text).replaceAll("\\s+", " ").strip();
            float[] vector = new float[dimensions()];
            for (int start = 0; start < body.length();) {
                int end = windowEnd(body, start, prefix);
                float[] part = delegate.embed(prefix + body.substring(start,end));
                if (part.length != vector.length) throw new IllegalStateException("Embedding dimension mismatch");
                for (int n = 0; n < vector.length; n++) vector[n] += part[n] * (end-start);
                start = end;
            }
            double norm = 0;
            for (float value : vector) norm += value * value;
            norm = Math.sqrt(norm);
            if (norm == 0 || !Double.isFinite(norm)) throw new IllegalStateException("Invalid embedding");
            for (int n = 0; n < vector.length; n++) vector[n] /= (float)norm;
            result.add(new Embedding(vector,result.size()));
        }
        return new EmbeddingResponse(result);
    }
    private int windowEnd(String text, int start, String prefix) {
        int remaining = text.codePointCount(start,text.length());
        int low = 1, high = remaining, best = 1;
        while (low <= high) {
            int middle = (low + high) / 2;
            int end = text.offsetByCodePoints(start,middle);
            if (tokenizer.encode(prefix + text.substring(start,end)).getIds().length <= 480) {
                best = middle;
                low = middle + 1;
            } else high = middle - 1;
        }
        int end = text.offsetByCodePoints(start,best);
        if (end < text.length()) {
            int space = text.lastIndexOf(' ',end-1);
            if (space > start + (end-start)*3/4) end = space+1;
        }
        return end;
    }
    @Override public void close() { tokenizer.close(); }
}
