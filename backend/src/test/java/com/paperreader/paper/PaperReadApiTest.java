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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"app.jwt.secret=test-only-secret-at-least-32-bytes-long",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
abstract class PaperApiFixture {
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
    Paper paper(String key){var now=LocalDateTime.now();return new Paper(2L,1L,"论文","作者",null,null,"sample.pdf",key,5,3,"READY",null,"READY",null,1,now,now);}
}

class PaperReadApiTest extends PaperApiFixture {
    @Test void searchPaginationAndEmptyList() throws Exception {
        when(papers.listAccessible(1L,"all","%方法%",20L,20)).thenReturn(java.util.List.of(paper("a.pdf")));
        when(papers.countAccessible(1L,"all","%方法%")).thenReturn(21L);
        mvc.perform(get("/api/v1/papers").param("q","方法").param("page","2").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(21)).andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("2")).andExpect(jsonPath("$.data.items[0].storageKey").doesNotExist());
        when(papers.listAccessible(1L,"owned",null,0L,20)).thenReturn(java.util.List.of());
        mvc.perform(get("/api/v1/papers").param("scope","owned").header("Authorization",authorization)).andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
    }
    @Test void detailAndStatusReturnContractFields() throws Exception {
        when(papers.findAccessible(2L,1L)).thenReturn(paper("a.pdf"));
        mvc.perform(get("/api/v1/papers/2").header("Authorization",authorization)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ownerId").value("1")).andExpect(jsonPath("$.data.storageKey").doesNotExist());
        mvc.perform(get("/api/v1/papers/2/parse-status").header("Authorization",authorization)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parseStatus").value("READY")).andExpect(jsonPath("$.data.indexStatus").value("READY"))
                .andExpect(jsonPath("$.data.pageCount").value(3)).andExpect(jsonPath("$.data.indexVersion").value(1));
    }
    @Test void fileReturnsPdfHeadersAndBytes() throws Exception {
        Path path=Files.createTempFile(directory,"read-",".pdf");byte[] bytes="%PDF-".getBytes(StandardCharsets.UTF_8);Files.write(path,bytes);
        try {
            when(papers.findAccessible(2L,1L)).thenReturn(paper(path.getFileName().toString()));
            mvc.perform(get("/api/v1/papers/2/file").header("Authorization",authorization)).andExpect(status().isOk())
                    .andExpect(content().contentType("application/pdf")).andExpect(content().bytes(bytes))
                    .andExpect(header().string("Content-Disposition",org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.startsWith("inline"),org.hamcrest.Matchers.containsString("sample.pdf"))))
                    .andExpect(header().string("Cache-Control","private, no-store"));
        } finally {Files.deleteIfExists(path);}
    }
    @Test void missingOrUnauthorizedResourcesAre404() throws Exception {
        for(String suffix:java.util.List.of("","/file","/parse-status"))
            mvc.perform(get("/api/v1/papers/99"+suffix).header("Authorization",authorization)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        when(papers.findAccessible(2L,1L)).thenReturn(paper("missing.pdf"));
        mvc.perform(get("/api/v1/papers/2/file").header("Authorization",authorization)).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("文件不存在"));
    }
    @Test void invalidQueriesAndMissingTokenAreRejected() throws Exception {
        for(String query:java.util.List.of("page=0","pageSize=101","page=x","scope=invalid"))
            mvc.perform(get("/api/v1/papers?"+query).header("Authorization",authorization)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/papers/not-id").header("Authorization",authorization)).andExpect(status().isBadRequest());
        for(String url:java.util.List.of("/api/v1/papers","/api/v1/papers/2","/api/v1/papers/2/file","/api/v1/papers/2/parse-status"))
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
    }
}
