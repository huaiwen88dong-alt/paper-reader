package com.paperreader.annotation;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.annotation.entity.Annotation;
import com.paperreader.annotation.mapper.AnnotationMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.group.mapper.GroupMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import java.time.*;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"app.jwt.secret=test-only-secret-at-least-32-bytes-long","spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class AnnotationApiTest {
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
    com.paperreader.term.mapper.TermMapper termMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.notification.mapper.NotificationMapper notificationMapper;
    @MockitoBean AnnotationMapper annotations;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    String authorization;
    @BeforeEach void setup(){
        var now=Instant.now();
        authorization="Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"student","unused-hash","学生",LocalDateTime.now()));
    }
    Annotation annotation(){var a=new Annotation();a.id=3L;a.userId=1L;a.paperId=2L;a.pageNo=1;a.quote="原文";a.color="#FFD";a.content="我的批注";a.createdAt=LocalDateTime.now();a.updatedAt=a.createdAt;return a;}
    void allowPaper(){var now=LocalDateTime.now();when(papers.findAccessible(2L,1L)).thenReturn(new Paper(2L,9L,"论文",null,null,null,"a.pdf","key",5,10,"READY",null,"READY",null,1,now,now));}
    @Test void createUsesAuthenticatedOwner() throws Exception {
        allowPaper();when(annotations.insert(any())).thenAnswer(i->{Annotation a=i.getArgument(0);a.id=3L;return 1;});
        mvc.perform(post("/api/v1/papers/2/annotations").header("Authorization",authorization).contentType("application/json").content("{\"pageNo\":1,\"content\":\"我的批注\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value("3")).andExpect(jsonPath("$.data.userId").value("1"))
                .andExpect(jsonPath("$.data.paperId").value("2")).andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(annotations).insert(argThat(a->a.userId==1L&&a.paperId==2L&&a.pageNo==1));
    }
    @Test void privateHistoryIsReadableWithoutCurrentPaperAccess() throws Exception {
        // Mapper 不授予论文访问权，但批注历史仍属于当前用户。
        when(annotations.list(2L,1L,0L,20)).thenReturn(List.of(annotation()));when(annotations.count(2L,1L)).thenReturn(1L);
        mvc.perform(get("/api/v1/papers/2/annotations").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].userId").value("1")).andExpect(jsonPath("$.data.items[0].pageNo").value(1))
                .andExpect(jsonPath("$.data.total").value(1));
        verify(annotations).list(2L,1L,0L,20);verifyNoInteractions(papers);
    }
    @Test void ownerCanDeleteAndResponseDataIsNull() throws Exception {
        when(annotations.findOwned(3L,1L)).thenReturn(annotation());
        mvc.perform(delete("/api/v1/annotations/3").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"data\":null")));
        verify(annotations).delete(3L,1L);
    }
    @Test void guessingOtherUsersAnnotationIdReturns404() throws Exception {
        mvc.perform(delete("/api/v1/annotations/99").header("Authorization",authorization)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        mvc.perform(patch("/api/v1/annotations/99").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"修改\"}"))
                .andExpect(status().isNotFound());
        verify(annotations,never()).delete(anyLong(),anyLong());verify(annotations,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void rejectsUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/api/v1/papers/2/annotations")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/papers/2/annotations").contentType("application/json").content("{\"pageNo\":1,\"content\":\"批注\"}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/annotations/3")).andExpect(status().isUnauthorized());
        verifyNoInteractions(annotations);
    }
    @Test void missingBlankAndOverlongContentReturns400() throws Exception {
        String[] bodies={"{}","{\"pageNo\":1,\"content\":\" \"}","{\"pageNo\":1,\"content\":\""+"a".repeat(10001)+"\"}"};
        for(String body:bodies)mvc.perform(post("/api/v1/papers/2/annotations").header("Authorization",authorization).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(annotations);
    }
    @Test void creatingRequiresPaperAccess() throws Exception {
        mvc.perform(post("/api/v1/papers/2/annotations").header("Authorization",authorization).contentType("application/json").content("{\"pageNo\":1,\"content\":\"批注\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        verify(annotations,never()).insert(any());
    }
    @Test void rejectsInvalidPagination() throws Exception {
        mvc.perform(get("/api/v1/papers/2/annotations?pageSize=101").header("Authorization",authorization)).andExpect(status().isBadRequest());
        verifyNoInteractions(annotations);
    }
    @Test void rejectsInvalidPageNoAndOverlongColor() throws Exception {
        allowPaper();
        String[] bodies={"{\"pageNo\":0,\"content\":\"批注\"}","{\"pageNo\":1,\"content\":\"批注\",\"color\":\""+"a".repeat(25)+"\"}"};
        for(String body:bodies)mvc.perform(post("/api/v1/papers/2/annotations").header("Authorization",authorization).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        verify(annotations,never()).insert(any());
    }
}
