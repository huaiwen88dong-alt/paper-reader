package com.paperreader.progress;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.progress.mapper.ProgressMapper;
import com.paperreader.learning.mapper.LearningMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import java.time.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"app.jwt.secret=test-only-secret-at-least-32-bytes-long","spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class ProgressApiTest {
    @MockitoBean UserMapper users;
    @MockitoBean PaperMapper papers;
    @MockitoBean NoteMapper notes;
    @MockitoBean GroupMapper groups;
    @MockitoBean com.paperreader.discussion.mapper.DiscussionMapper discussion;
    @MockitoBean ProgressMapper progress;
    @MockitoBean LearningMapper learning;
    @MockitoBean com.paperreader.annotation.mapper.AnnotationMapper annotationMapper;
    @MockitoBean com.paperreader.term.mapper.TermMapper termMapper;
    @MockitoBean com.paperreader.notification.mapper.NotificationMapper notificationMapper;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    String authorization;
    @BeforeEach void setup(){
        var now=Instant.now();
        authorization="Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"student","unused-hash","学生",LocalDateTime.now()));
    }
    void allowPaper(){var now=LocalDateTime.now();when(papers.findAccessible(2L,1L)).thenReturn(new Paper(2L,9L,"论文",null,null,null,"a.pdf","key",5,10,"READY",null,"READY",null,1,now,now));}
    @Test void missingProgressReturnsDefaultUnread() throws Exception {
        mvc.perform(get("/api/v1/papers/2/progress").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.paperId").value("2")).andExpect(jsonPath("$.data.lastPage").value(1))
                .andExpect(jsonPath("$.data.status").value("UNREAD")).andExpect(jsonPath("$.data.updatedAt").value(org.hamcrest.Matchers.nullValue()));
        verify(progress).find(1L,2L);
        verifyNoInteractions(papers);
    }
    @Test void savingProgressRequiresAccessAndValidates() throws Exception {
        allowPaper();when(progress.upsert(any())).thenReturn(1);
        mvc.perform(put("/api/v1/papers/2/progress").header("Authorization",authorization).contentType("application/json").content("{\"lastPage\":5,\"status\":\"READING\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.lastPage").value(5)).andExpect(jsonPath("$.data.status").value("READING"));
        verify(progress).upsert(argThat(p->p.userId==1L&&p.paperId==2L&&p.lastPage==5&&"READING".equals(p.status)));
        // 无访问权时记录进度被拒
        mvc.perform(put("/api/v1/papers/3/progress").header("Authorization",authorization).contentType("application/json").content("{\"lastPage\":1,\"status\":\"READING\"}"))
                .andExpect(status().isNotFound());
        // 非法页码与状态
        mvc.perform(put("/api/v1/papers/2/progress").header("Authorization",authorization).contentType("application/json").content("{\"lastPage\":0,\"status\":\"READING\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/papers/2/progress").header("Authorization",authorization).contentType("application/json").content("{\"lastPage\":1,\"status\":\"INVALID\"}"))
                .andExpect(status().isBadRequest());
    }
}
