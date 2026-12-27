package com.paperreader.paper;

import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.group.mapper.GroupMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"app.jwt.secret=test-only-secret-at-least-32-bytes-long",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class PaperUploadApiTest {
    @TempDir static Path directory;
    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry){registry.add("app.storage.paper-dir",()->directory.toString());}
    @MockitoBean UserMapper users;
    @MockitoBean PaperMapper papers;
    @MockitoBean NoteMapper notes;
    @MockitoBean GroupMapper groups;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.discussion.mapper.DiscussionMapper discussion;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.progress.mapper.ProgressMapper progressMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.learning.mapper.LearningMapper learningMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.annotation.mapper.AnnotationMapper annotationMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.term.mapper.TermMapper termMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.notification.mapper.NotificationMapper notificationMapper;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    String authorization;

    @BeforeEach void setup(){
        var now=Instant.now();
        authorization="Bearer "+encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),JwtClaimsSet.builder().issuer("paper-reader")
                .subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"student","unused-hash","学生",LocalDateTime.now(ZoneOffset.UTC)));
    }
    MockMultipartFile file(String name,String mime,String content){
        return new MockMultipartFile("file",name,mime,content.getBytes(StandardCharsets.UTF_8));
    }
    MockMultipartFile pdf(){return file("sample.pdf","application/pdf","%PDF-1.7\n%%EOF");}
    @AfterEach void cleanFiles() throws Exception {
        // 只清理由本测试的 JUnit 临时目录产生的文件。
        try(var files=Files.list(directory)){for(Path path:files.toList())Files.deleteIfExists(path);}
    }
    @Test void authenticatedUploadReturns201AndHidesStorageKey() throws Exception {
        when(papers.insert(any())).thenAnswer(call->{
            Paper p=call.getArgument(0);
            when(papers.findSaved(p.storageKey(),1L)).thenReturn(new Paper(2L,p.ownerId(),p.title(),p.authors(),
                    p.abstractText(),p.keywords(),p.originalFilename(),p.storageKey(),p.fileSize(),null,"PENDING",null,
                    "PENDING",null,1,p.createdAt(),p.updatedAt()));
            return 1;
        });
        mvc.perform(multipart("/api/v1/papers").file(pdf()).param("title","测试论文").param("authors","作者")
                .header("Authorization",authorization))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value("2")).andExpect(jsonPath("$.data.ownerId").value("1"))
                .andExpect(jsonPath("$.data.title").value("测试论文")).andExpect(jsonPath("$.data.authors").value("作者"))
                .andExpect(jsonPath("$.data.parseStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.storageKey").doesNotExist())
                .andExpect(jsonPath("$.data.storagePath").doesNotExist())
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(papers).insert(argThat(p->p.ownerId()==1L && !p.storageKey().equals("sample.pdf")));
        try(var files=Files.list(directory)){assertEquals(1,files.count());}
    }
    @Test void unauthenticatedUploadReturns401() throws Exception {
        mvc.perform(multipart("/api/v1/papers").file(pdf()).param("title","论文"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40101));
        verifyNoInteractions(papers);
    }
    @Test void missingFileOrTitleReturns400() throws Exception {
        mvc.perform(multipart("/api/v1/papers").param("title","论文").header("Authorization",authorization))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        mvc.perform(multipart("/api/v1/papers").file(pdf()).header("Authorization",authorization))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(papers);
    }
    @Test void overlongTitleReturns400() throws Exception {
        mvc.perform(multipart("/api/v1/papers").file(pdf()).param("title","a".repeat(301)).header("Authorization",authorization))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(papers);
    }
    @Test void wrongExtensionMimeOrSignatureReturns415() throws Exception {
        var invalid=new MockMultipartFile[]{file("a.txt","application/pdf","%PDF-"),
                file("a.pdf","text/plain","%PDF-"),file("a.pdf","application/pdf","not a pdf")};
        for(var file:invalid){
            mvc.perform(multipart("/api/v1/papers").file(file).param("title","论文").header("Authorization",authorization))
                    .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value(41501));
        }
        verifyNoInteractions(papers);
        try(var files=Files.list(directory)){assertEquals(0,files.count());}
    }
}
