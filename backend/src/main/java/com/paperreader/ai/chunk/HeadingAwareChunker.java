package com.paperreader.ai.chunk;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class HeadingAwareChunker extends FixedChunker {
    private static final Pattern HEADING = Pattern.compile(
            "(?iu)^(?:\\d+(?:\\.\\d+)*[.、]?\\s+.{2,100}|(?:abstract|introduction|background|materials? and methods|methods?|results?|discussion|conclusions?|references|摘要|引言|材料与方法|结果|讨论|结论)\\s*[:：]?)$");

    public HeadingAwareChunker(int tokens, int overlap) { super(tokens, overlap); }

    @Override public List<Draft> split(List<Page> pages) {
        List<Draft> result = new ArrayList<>();
        String section = null;
        for (Page page : pages) {
            int from = 0, offset = 0;
            for (String line : page.text().split("(?<=\n)", -1)) {
                String heading = line.strip();
                // Bibliography entries such as "20. Hagiwara ... (2017)." are not section headings.
                boolean bibliography = section != null && section.matches("(?iu).*\\b(references|bibliography)\\b.*|参考文献");
                if (!bibliography && HEADING.matcher(heading).matches()) {
                    range(page, from, offset, section, section == null ? "PARAGRAPH_FALLBACK" : "HEADING_AWARE", result);
                    from = offset;
                    section = heading;
                }
                offset += line.length();
            }
            range(page, from, page.text().length(), section,
                    section == null ? "PARAGRAPH_FALLBACK" : "HEADING_AWARE", result);
        }
        return result;
    }
}
