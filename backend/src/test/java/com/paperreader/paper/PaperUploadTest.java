package com.paperreader.paper;
import com.paperreader.paper.service.PaperService;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.file.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class PaperUploadTest {
    @TempDir Path directory;
    PaperMapper mapper;
    PaperService service;
    @BeforeEach void setup() {
        mapper=mock(PaperMapper.class);
        service=new PaperService(mapper,mock(AuthService.class),directory.toString());
    }
    MockMultipartFile pdf() { return new MockMultipartFile("file","../../sample.pdf","application/pdf","%PDF-1.7\n%%EOF".getBytes()); }
    @Test void storesRandomFilenameAndReturnsNoStoragePath() throws Exception {
        when(mapper.insert(any())).thenAnswer(invocation -> {
            Paper p=invocation.getArgument(0);
            when(mapper.findSaved(p.storageKey(),1L)).thenReturn(new Paper(2L,p.ownerId(),p.title(),p.authors(),p.abstractText(),p.keywords(),p.originalFilename(),p.storageKey(),p.fileSize(),null,"PENDING",null,"PENDING",null,1,p.createdAt(),p.updatedAt()));
            return 1;
        });
        var response=service.upload("1",pdf(),"论文",null,null,null);
        assertEquals("2",response.id()); assertEquals("sample.pdf",response.originalFilename());
        assertEquals("PENDING",response.parseStatus());
        try(var files=Files.list(directory)) { var list=files.toList(); assertEquals(1,list.size()); assertNotEquals("sample.pdf",list.get(0).getFileName().toString()); }
    }
    @Test void invalidSignatureIsRejectedAndCleaned() throws Exception {
        var file=new MockMultipartFile("file","sample.pdf","application/pdf","not pdf".getBytes());
        var ex=assertThrows(BusinessException.class,()->service.upload("1",file,"论文",null,null,null));
        assertEquals(41501,ex.getCode()); verifyNoInteractions(mapper);
        try(var files=Files.list(directory)) { assertEquals(0,files.count()); }
    }
    @Test void databaseFailureCleansFile() throws Exception {
        when(mapper.insert(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("unavailable"));
        assertThrows(org.springframework.dao.DataAccessException.class,()->service.upload("1",pdf(),"论文",null,null,null));
        try(var files=Files.list(directory)) { assertEquals(0,files.count()); }
    }
    @Test void allowsLimitedLeadingWhitespaceButRejectsAnExecutablePrefix() {
        when(mapper.insert(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("reached persistence"));
        var whitespace=new MockMultipartFile("file","a.pdf","application/pdf"," \r\n%PDF-1.7\n%%EOF".getBytes());
        assertThrows(org.springframework.dao.DataAccessException.class,()->service.upload("1",whitespace,"论文",null,null,null));
        var prefix=new MockMultipartFile("file","a.pdf","application/pdf","MZ%PDF-1.7".getBytes());
        assertEquals(41501,assertThrows(BusinessException.class,()->service.upload("1",prefix,"论文",null,null,null)).getCode());
    }
    @Test void rejectsEmptyTitleAndWrongMime() {
        assertThrows(BusinessException.class,()->service.upload("1",pdf()," ",null,null,null));
        var file=new MockMultipartFile("file","a.pdf","text/plain","%PDF-".getBytes());
        assertThrows(BusinessException.class,()->service.upload("1",file,"论文",null,null,null));
        verifyNoInteractions(mapper);
    }
    @Test void rejectsEmptyAndDeclaredOversize() {
        var empty=new MockMultipartFile("file","a.pdf","application/pdf",new byte[0]);
        assertEquals(40001,assertThrows(BusinessException.class,()->service.upload("1",empty,"论文",null,null,null)).getCode());
        var large=mock(org.springframework.web.multipart.MultipartFile.class);when(large.isEmpty()).thenReturn(false);when(large.getSize()).thenReturn(20L*1024*1024+1);
        assertEquals(41301,assertThrows(BusinessException.class,()->service.upload("1",large,"论文",null,null,null)).getCode());verifyNoInteractions(mapper);
    }
    @Test void streamingLimitDoesNotTrustDeclaredSize() throws Exception {
        var file=mock(org.springframework.web.multipart.MultipartFile.class);
        when(file.getSize()).thenReturn(5L);when(file.isEmpty()).thenReturn(false);when(file.getOriginalFilename()).thenReturn("a.pdf");when(file.getContentType()).thenReturn("application/pdf");
        when(file.getInputStream()).thenReturn(new java.io.ByteArrayInputStream(new byte[20*1024*1024+1]));
        assertEquals(41301,assertThrows(BusinessException.class,()->service.upload("1",file,"论文",null,null,null)).getCode());
        verifyNoInteractions(mapper);try(var files=Files.list(directory)){assertEquals(0,files.count());}
    }
    @Test void ioFailureLeavesNoTemporaryFiles() throws Exception {
        var file=mock(org.springframework.web.multipart.MultipartFile.class);
        when(file.getSize()).thenReturn(5L);when(file.isEmpty()).thenReturn(false);when(file.getOriginalFilename()).thenReturn("a.pdf");when(file.getContentType()).thenReturn("application/pdf");
        when(file.getInputStream()).thenThrow(new java.io.IOException("test failure"));
        assertEquals(50001,assertThrows(BusinessException.class,()->service.upload("1",file,"论文",null,null,null)).getCode());
        verifyNoInteractions(mapper);try(var files=Files.list(directory)){assertEquals(0,files.count());}
    }
}
