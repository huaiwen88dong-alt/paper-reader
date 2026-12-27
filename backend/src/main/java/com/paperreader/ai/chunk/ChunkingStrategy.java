package com.paperreader.ai.chunk;

import java.util.List;

public interface ChunkingStrategy {
    record Page(int pageNo, String text) {}
    record Draft(int pageNo, int startOffset, int endOffset, String content,
                 String sectionPath, int tokenCount, String strategy) {}
    List<Draft> split(List<Page> pages);
}
