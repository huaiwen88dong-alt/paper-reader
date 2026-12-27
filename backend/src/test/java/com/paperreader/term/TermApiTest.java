package com.paperreader.term;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.term.entity.Term;
import com.paperreader.term.mapper.TermMapper;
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
class TermApiTest {
    @MockitoBean UserMapper users;
    @MockitoBean PaperMapper papers;
    @MockitoBean NoteMapper notes;
    @MockitoBean GroupMapper groups;
    @MockitoBean TermMapper terms;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.discussion.mapper.DiscussionMapper discussion;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.progress.mapper.ProgressMapper progressMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.learning.mapper.LearningMapper learningMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.annotation.mapper.AnnotationMapper annotationMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.notification.mapper.NotificationMapper notificationMapper;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    String authorization;
    @BeforeEach void setup(){
        var now=Instant.now();
        authorization="Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"student","unused-hash","学生",LocalDateTime.now()));
    }
    Term term(){var t=new Term();t.id=3L;t.userId=1L;t.paperId=2L;t.term="术语";t.definition="释义";t.createdAt=LocalDateTime.now();t.updatedAt=t.createdAt;return t;}
    void allowPaper(){var now=LocalDateTime.now();when(papers.findAccessible(2L,1L)).thenReturn(new Paper(2L,9L,"论文",null,null,null,"a.pdf","key",5,10,"READY",null,"READY",null,1,now,now));}
    @Test void createRequiresPaperAccessAndUsesAuthenticatedOwner() throws Exception {
        allowPaper();when(terms.insert(any())).thenAnswer(i->{Term t=i.getArgument(0);t.id=3L;return 1;});
        mvc.perform(post("/api/v1/papers/2/terms").header("Authorization",authorization).contentType("application/json").content("{\"term\":\"术语\",\"definition\":\"释义\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value("3")).andExpect(jsonPath("$.data.userId").value("1"))
                .andExpect(jsonPath("$.data.term").value("术语")).andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(terms).insert(argThat(t->t.userId==1L&&t.paperId==2L&&"术语".equals(t.term)));
    }
    @Test void listIsReadableWithoutCurrentPaperAccess() throws Exception {
        // Mapper 不授予论文访问权，但术语库仍属于当前用户。
        when(terms.list(2L,1L,null,0L,20)).thenReturn(List.of(term()));when(terms.count(2L,1L,null)).thenReturn(1L);
        mvc.perform(get("/api/v1/papers/2/terms").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].userId").value("1")).andExpect(jsonPath("$.data.total").value(1));
        verify(terms).list(2L,1L,null,0L,20);verifyNoInteractions(papers);
    }
    @Test void ownerCanPatchAndResponseReflectsUpdate() throws Exception {
        when(terms.findOwned(3L,1L)).thenReturn(term());
        mvc.perform(patch("/api/v1/terms/3").header("Authorization",authorization).contentType("application/json").content("{\"definition\":\"新释义\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0)).andExpect(jsonPath("$.data.id").value("3"));
        verify(terms).update(eq(3L),eq(1L),any(),any());
    }
    @Test void ownerCanDeleteAndResponseDataIsNull() throws Exception {
        when(terms.findOwned(3L,1L)).thenReturn(term());
        mvc.perform(delete("/api/v1/terms/3").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"data\":null")));
        verify(terms).delete(3L,1L);
    }
    @Test void guessingOtherUsersTermIdReturns404() throws Exception {
        mvc.perform(delete("/api/v1/terms/99").header("Authorization",authorization)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        mvc.perform(patch("/api/v1/terms/99").header("Authorization",authorization).contentType("application/json").content("{\"definition\":\"修改\"}"))
                .andExpect(status().isNotFound());
        verify(terms,never()).delete(anyLong(),anyLong());verify(terms,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void rejectsUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/api/v1/papers/2/terms")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/papers/2/terms").contentType("application/json").content("{\"term\":\"术语\",\"definition\":\"释义\"}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/terms/3")).andExpect(status().isUnauthorized());
        verifyNoInteractions(terms);
    }
    @Test void missingBlankAndOverlongReturns400() throws Exception {
        String[] bodies={"{}","{\"term\":\" \",\"definition\":\"释义\"}","{\"term\":\""+"a".repeat(201)+"\",\"definition\":\"释义\"}","{\"term\":\"术语\",\"definition\":\" \"}","{\"term\":\"术语\",\"definition\":\""+"a".repeat(10001)+"\"}"};
        for(String body:bodies)mvc.perform(post("/api/v1/papers/2/terms").header("Authorization",authorization).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(terms);
    }
    @Test void creatingRequiresPaperAccess() throws Exception {
        mvc.perform(post("/api/v1/papers/2/terms").header("Authorization",authorization).contentType("application/json").content("{\"term\":\"术语\",\"definition\":\"释义\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        verify(terms,never()).insert(any());
    }
    @Test void rejectsInvalidPagination() throws Exception {
        mvc.perform(get("/api/v1/papers/2/terms?pageSize=101").header("Authorization",authorization)).andExpect(status().isBadRequest());
        verifyNoInteractions(terms);
    }
    @Test void forwardsSearchQueryToMapper() throws Exception {
        when(terms.list(2L,1L,"术",0L,20)).thenReturn(List.of(term()));when(terms.count(2L,1L,"术")).thenReturn(1L);
        mvc.perform(get("/api/v1/papers/2/terms").param("q","术").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        verify(terms).list(2L,1L,"术",0L,20);
    }
}
