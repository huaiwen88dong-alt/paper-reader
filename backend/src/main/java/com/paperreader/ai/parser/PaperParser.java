package com.paperreader.ai.parser;

import com.paperreader.ai.chunk.ChunkingStrategy.Page;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

public final class PaperParser {
    public List<Page> parse(Path file) throws IOException {
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(60).toNanos();
        try (var pdf = Loader.loadPDF(file.toFile())) {
            if (pdf.isEncrypted() || !pdf.getCurrentAccessPermission().canExtractContent())
                throw new IOException("PDF does not allow text extraction");
            if (pdf.getNumberOfPages() > 500) throw new IOException("PDF exceeds 500 pages");
            var stripper = new PDFTextStripper();
            // Publisher content streams preserve columns; sorting globally by y interleaves them.
            stripper.setSortByPosition(false);
            var pages = new ArrayList<Page>();
            int chars = 0;
            for (int n = 1; n <= pdf.getNumberOfPages(); n++) {
                if (Thread.currentThread().isInterrupted() || System.nanoTime() > deadline)
                    throw new IOException("Parsing interrupted or time limit exceeded");
                stripper.setStartPage(n);
                stripper.setEndPage(n);
                String text = stripper.getText(pdf);
                chars += text.length();
                if (chars > 5_000_000) throw new IOException("PDF text limit exceeded");
                pages.add(new Page(n, text));
            }
            if (pages.stream().allMatch(p -> p.text().isBlank())) throw new IOException("No extractable text");
            return pages;
        }
    }
}
