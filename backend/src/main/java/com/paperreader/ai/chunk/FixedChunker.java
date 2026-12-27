package com.paperreader.ai.chunk;

import java.util.ArrayList;
import java.util.List;

public class FixedChunker implements ChunkingStrategy {
    protected final int tokens;
    protected final int overlap;

    public FixedChunker(int tokens, int overlap) {
        if (tokens < 100 || overlap < 0 || overlap >= tokens) throw new IllegalArgumentException("Invalid chunk budget");
        this.tokens = tokens;
        this.overlap = overlap;
    }

    // Conservative, reproducible estimate: CJK code point = 1 token, other characters = 1/3.
    // The exact original UTF-16 offsets are retained independently of this estimate.
    public static int estimate(String text) {
        int units = text.codePoints().map(c -> c > 0x2e7f ? 3 : 1).sum();
        return (units + 2) / 3;
    }

    @Override public List<Draft> split(List<Page> pages) {
        List<Draft> result = new ArrayList<>();
        for (Page page : pages) range(page, 0, page.text().length(), null, "FIXED", result);
        return result;
    }

    protected void range(Page page, int from, int to, String section, String strategy, List<Draft> result) {
        String text = page.text();
        for (int start = from; start < to;) {
            int end = advance(text, start, to, tokens);
            String content = text.substring(start, end);
            if (!content.isBlank()) result.add(new Draft(page.pageNo(), start, end, content,
                    section, estimate(content), strategy));
            if (end == to) break;
            int back = end, units = 0;
            while (back > start && units < overlap * 3) {
                int cp = text.codePointBefore(back);
                units += cp > 0x2e7f ? 3 : 1;
                back -= Character.charCount(cp);
            }
            start = Math.max(start + Character.charCount(text.codePointAt(start)), back);
        }
    }

    private int advance(String text, int start, int to, int budget) {
        int end = start, units = 0;
        while (end < to && units < budget * 3) {
            int cp = text.codePointAt(end);
            units += cp > 0x2e7f ? 3 : 1;
            end += Character.charCount(cp);
        }
        // Prefer a line/paragraph boundary near the end, without exceeding the budget.
        if (end < to) {
            int newline = text.lastIndexOf('\n', end - 1);
            if (newline > start + (end - start) * 3 / 4) end = newline + 1;
        }
        return end;
    }
}
