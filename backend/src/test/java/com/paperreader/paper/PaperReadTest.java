package com.paperreader.paper;
import com.paperreader.paper.service.PaperService;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class PaperReadTest {
    @TempDir Path directory;
    PaperMapper mapper;
    PaperService service;
    @BeforeEach void setup() {
        mapper=mock(PaperMapper.class);
        service=new PaperService(mapper,mock(AuthService.class),directory.toString());
    }
    Paper paper(String key) {
        var now=LocalDateTime.now();
        return new Paper(2L,1L,"论文",null,null,null,"论文.pdf",key,5,null,"PENDING",null,"PENDING",null,1,now,now);
    }
    @Test void paginatesAndPassesUserAndSearch() {
        when(mapper.listAccessible(1L,"all","%method%",20L,20)).thenReturn(List.of(paper("a.pdf")));
        when(mapper.countAccessible(1L,"all","%method%")).thenReturn(21L);
        var page=service.list("1","method","all",2,20);
        assertEquals(21,page.total()); assertEquals("2",page.items().get(0).id());
        assertEquals(2,page.page());
    }
    @Test void emptyListAndInvalidPaging() {
        when(mapper.listAccessible(1L,"owned",null,0L,20)).thenReturn(List.of());
        assertTrue(service.list("1",null,"owned",1,20).items().isEmpty());
        assertThrows(BusinessException.class,()->service.list("1",null,"all",0,20));
        assertThrows(BusinessException.class,()->service.list("1",null,"all",1,101));
        assertThrows(BusinessException.class,()->service.list("1",null,"invalid",1,20));
    }
    @Test void unauthorizedPaperCannotBeRead() {
        assertEquals(40401,assertThrows(BusinessException.class,()->service.detail("3","2")).getCode());
        assertThrows(BusinessException.class,()->service.file("3","2"));
        verify(mapper,times(2)).findAccessible(2L,3L);
    }
    @Test void authorizedPdfIsReadable() throws Exception {
        Files.writeString(directory.resolve("a.pdf"),"%PDF-");
        when(mapper.findAccessible(2L,1L)).thenReturn(paper("a.pdf"));
        var file=service.file("1","2");
        assertEquals(5,file.size()); assertEquals("论文.pdf",file.filename());
        try(var input=file.resource().getInputStream()) { assertEquals("%PDF-",new String(input.readAllBytes())); }
    }
    @Test void statusUsesReadPermission() {
        when(mapper.findAccessible(2L,1L)).thenReturn(paper("a.pdf"));
        assertEquals("PENDING",service.status("1","2").indexStatus());
        assertEquals(40401,assertThrows(BusinessException.class,()->service.status("3","2")).getCode());
    }
    @Test void onlyOwnerCanUpdate() {
        when(mapper.findAccessible(2L,3L)).thenReturn(paper("a.pdf"));
        var body=new com.paperreader.paper.dto.request.UpdatePaperRequest("新标题",null,null,null);
        assertEquals(40301,assertThrows(BusinessException.class,()->service.update("3","2",body)).getCode());
        verify(mapper,never()).updateMetadata(any(),any(),any(),any());
    }
    @Test void ownerCanPatchAndOmittedFieldsRemainUntouched() {
        when(mapper.findAccessible(2L,1L)).thenReturn(paper("a.pdf"));
        var body=new com.paperreader.paper.dto.request.UpdatePaperRequest(null,"新作者",null,null);
        service.update("1","2",body);
        verify(mapper).updateMetadata(eq(2L),eq(1L),eq(body),any());
        assertNull(body.title());
    }
    @Test void invalidTitleIsRejectedAndEmptyPatchIsNoOp() {
        when(mapper.findAccessible(2L,1L)).thenReturn(paper("a.pdf"));
        assertThrows(BusinessException.class,()->service.update("1","2",new com.paperreader.paper.dto.request.UpdatePaperRequest(" ",null,null,null)));
        service.update("1","2",new com.paperreader.paper.dto.request.UpdatePaperRequest(null,null,null,null));
        verify(mapper,never()).updateMetadata(any(),any(),any(),any());
    }
    @Test void missingAndEscapingFilesAreRejected() {
        when(mapper.findAccessible(2L,1L)).thenReturn(paper("missing.pdf"));
        assertThrows(BusinessException.class,()->service.file("1","2"));
        when(mapper.findAccessible(2L,1L)).thenReturn(paper("../outside.pdf"));
        assertThrows(BusinessException.class,()->service.file("1","2"));
        assertEquals(40001,assertThrows(BusinessException.class,()->service.detail("1","oops")).getCode());
    }
}
