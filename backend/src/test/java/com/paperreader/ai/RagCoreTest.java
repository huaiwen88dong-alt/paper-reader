package com.paperreader.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.AiData.Chunk;
import com.paperreader.ai.chunk.*;
import com.paperreader.ai.citation.CitationValidator;
import com.paperreader.ai.index.VectorIndex;
import com.paperreader.ai.parser.PaperParser;
import com.paperreader.common.exception.BusinessException;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RagCoreTest {
    @TempDir Path directory;
    @Test void chunksPreserveUtf16AndCoverEveryCharacter() {
        String text="中英文😀 text without boundaries ".repeat(500);
        for(var strategy:List.of(new FixedChunker(600,75),new HeadingAwareChunker(600,75))) {
            var drafts=strategy.split(List.of(new ChunkingStrategy.Page(2,text)));
            boolean[] covered=new boolean[text.length()];
            for(var draft:drafts){
                assertEquals(2,draft.pageNo());
                assertEquals(text.substring(draft.startOffset(),draft.endOffset()),draft.content());
                assertFalse(Character.isLowSurrogate(draft.content().charAt(0)));
                assertFalse(Character.isHighSurrogate(draft.content().charAt(draft.content().length()-1)));
                assertTrue(draft.tokenCount()<=601);
                for(int n=draft.startOffset();n<draft.endOffset();n++)covered[n]=true;
            }
            for(boolean value:covered)assertTrue(value);
        }
    }
    @Test void headingsDoNotOverlapAcrossSectionsAndCarryAcrossPages() {
        String text="1 Introduction\n"+"text ".repeat(500)+"\n2 Methods\nmethod data";
        var drafts=new HeadingAwareChunker(600,75).split(List.of(new ChunkingStrategy.Page(1,text),new ChunkingStrategy.Page(2,"continued method")));
        assertEquals("2 Methods",drafts.get(drafts.size()-1).sectionPath());
        assertTrue(drafts.stream().noneMatch(d->d.content().contains("Introduction")&&d.content().contains("2 Methods")));
        assertEquals("PARAGRAPH_FALLBACK",new HeadingAwareChunker(600,75).split(List.of(new ChunkingStrategy.Page(1,"ordinary text"))).get(0).strategy());
    }
    @Test void pdfParserPreservesPhysicalPagesAndRejectsEmptyDocuments() throws Exception {
        var file=directory.resolve("sample.pdf");
        try(var pdf=new PDDocument()) {
            for(String text:List.of("First page","Second page")) {
                var page=new PDPage();pdf.addPage(page);
                try(var stream=new PDPageContentStream(pdf,page)){stream.beginText();stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);stream.newLineAtOffset(50,700);stream.showText(text);stream.endText();}
            }
            pdf.save(file.toFile());
        }
        var pages=new PaperParser().parse(file);
        assertEquals(2,pages.size());assertEquals(2,pages.get(1).pageNo());assertTrue(pages.get(1).text().contains("Second page"));
        try(var pdf=new PDDocument()){pdf.addPage(new PDPage());pdf.save(directory.resolve("empty.pdf").toFile());}
        assertThrows(java.io.IOException.class,()->new PaperParser().parse(directory.resolve("empty.pdf")));
    }
    @Test void citationsRejectInventedIdsMissingNumbersAndFalseSupportedStatus() {
        var validator=new CitationValidator(new ObjectMapper());
        var context=List.of(new Chunk(42,1,2,3,1,"real evidence","Methods","test"));
        var valid="{\"answer\":\"依据 [1]\",\"evidenceStatus\":\"SUPPORTED\",\"evidenceRefs\":[{\"citationNo\":1,\"chunkId\":\"42\"}]}";
        assertEquals("42",validator.validate(valid,context).evidenceRefs().get(0).chunkId());
        assertThrows(BusinessException.class,()->validator.validate(valid.replace("42","43"),context));
        assertThrows(BusinessException.class,()->validator.validate(valid.replace("[1]","[2]"),context));
        assertThrows(BusinessException.class,()->validator.validate("{\"answer\":\"猜测\",\"evidenceStatus\":\"SUPPORTED\",\"evidenceRefs\":[]}",context));
        assertEquals("INSUFFICIENT",validator.validate("{\"answer\":\"证据不足\",\"evidenceStatus\":\"INSUFFICIENT\",\"evidenceRefs\":[]}",context).evidenceStatus());
    }
    @Test void vectorIdsAreStableAndSeparatePapersAndVersions() {
        var a=new Chunk(42,1,2,3,1,"text",null,"test");
        assertEquals(VectorIndex.pointId(a),VectorIndex.pointId(a));
        assertNotEquals(VectorIndex.pointId(a),VectorIndex.pointId(new Chunk(42,2,2,3,1,"text",null,"test")));
        assertNotEquals(VectorIndex.pointId(a),VectorIndex.pointId(new Chunk(42,1,2,3,2,"text",null,"test")));
    }
    @Test void twoColumnContentOrderDoesNotInterleaveLines() throws Exception {
        var file=directory.resolve("columns.pdf");
        try(var pdf=new PDDocument()) {
            var page=new PDPage(); pdf.addPage(page);
            try(var stream=new PDPageContentStream(pdf,page)) {
                for(int column=0;column<2;column++) for(int line=0;line<2;line++) {
                    stream.beginText(); stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);
                    stream.newLineAtOffset(40+300*column,700-30*line);
                    stream.showText((column==0?"Left":"Right")+line); stream.endText();
                }
            }
            pdf.save(file.toFile());
        }
        String text=new PaperParser().parse(file).get(0).text();
        assertTrue(text.indexOf("Left1")<text.indexOf("Right0"));
    }
}
