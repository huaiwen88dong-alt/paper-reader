package com.paperreader.note;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.entity.Note;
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
class NoteApiTest {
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
        authorization="Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"student","unused-hash","学生",LocalDateTime.now()));
    }
    Note note(){var n=new Note();n.id=3L;n.userId=1L;n.paperId=2L;n.type="GENERAL";n.content="我的笔记";n.createdAt=LocalDateTime.now();n.updatedAt=n.createdAt;return n;}
    void allowPaper(){var now=LocalDateTime.now();when(papers.findAccessible(2L,1L)).thenReturn(new Paper(2L,9L,"论文",null,null,null,"a.pdf","key",5,10,"READY",null,"READY",null,1,now,now));}
    @Test void createDefaultsTypeAndUsesAuthenticatedOwner() throws Exception {
        allowPaper();when(notes.insert(any())).thenAnswer(i->{Note n=i.getArgument(0);n.id=3L;return 1;});
        mvc.perform(post("/api/v1/papers/2/notes").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"我的笔记\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value("3")).andExpect(jsonPath("$.data.userId").value("1"))
                .andExpect(jsonPath("$.data.type").value("GENERAL")).andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(notes).insert(argThat(n->n.userId==1L&&n.paperId==2L));
    }
    @Test void privateHistoryIsReadableWithoutCurrentPaperAccess() throws Exception {
        // Mapper 不授予论文访问权，但笔记历史仍属于当前用户。
        when(notes.list(2L,1L,0L,20)).thenReturn(List.of(note()));when(notes.count(2L,1L)).thenReturn(1L);
        mvc.perform(get("/api/v1/papers/2/notes").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].userId").value("1")).andExpect(jsonPath("$.data.total").value(1));
        verify(notes).list(2L,1L,0L,20);verifyNoInteractions(papers);
    }
    @Test void ownerCanDeleteAndResponseDataIsNull() throws Exception {
        when(notes.findOwned(3L,1L)).thenReturn(note());
        mvc.perform(delete("/api/v1/notes/3").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"data\":null")));
        verify(notes).delete(3L,1L);
    }
    @Test void guessingOtherUsersNoteIdReturns404() throws Exception {
        mvc.perform(delete("/api/v1/notes/99").header("Authorization",authorization)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        mvc.perform(patch("/api/v1/notes/99").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"修改\"}"))
                .andExpect(status().isNotFound());
        verify(notes,never()).delete(anyLong(),anyLong());verify(notes,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void rejectsUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/api/v1/papers/2/notes")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/papers/2/notes").contentType("application/json").content("{\"content\":\"笔记\"}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/notes/3")).andExpect(status().isUnauthorized());
        verifyNoInteractions(notes);
    }
    @Test void missingBlankAndOverlongContentReturns400() throws Exception {
        String[] bodies={"{}","{\"content\":\" \"}","{\"content\":\""+"a".repeat(10001)+"\"}"};
        for(String body:bodies)mvc.perform(post("/api/v1/papers/2/notes").header("Authorization",authorization).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        verifyNoInteractions(notes);
    }
    @Test void creatingRequiresPaperAccess() throws Exception {
        mvc.perform(post("/api/v1/papers/2/notes").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"笔记\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        verify(notes,never()).insert(any());
    }
    @Test void rejectsInvalidPagination() throws Exception {
        mvc.perform(get("/api/v1/papers/2/notes?pageSize=101").header("Authorization",authorization)).andExpect(status().isBadRequest());
        verifyNoInteractions(notes);
    }
    @Test void rejectsInvalidSourcePageAndType() throws Exception {
        allowPaper();when(notes.pageCount(2L)).thenReturn(10);
        String[] bodies={"{\"content\":\"笔记\",\"sourceMessageId\":\"99\"}","{\"content\":\"笔记\",\"pageNo\":11}","{\"content\":\"笔记\",\"type\":\"INVALID\"}"};
        for(String body:bodies)mvc.perform(post("/api/v1/papers/2/notes").header("Authorization",authorization).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        verify(notes,never()).insert(any());
    }
    @Test void acceptsOwnedAssistantSourceAndValidPage() throws Exception {
        allowPaper();when(notes.pageCount(2L)).thenReturn(10);when(notes.sourceAllowed(7L,1L,2L)).thenReturn(1);
        when(notes.insert(any())).thenAnswer(i->{Note n=i.getArgument(0);n.id=3L;return 1;});
        mvc.perform(post("/api/v1/papers/2/notes").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"笔记\",\"sourceMessageId\":\"7\",\"pageNo\":5}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.sourceMessageId").value("7")).andExpect(jsonPath("$.data.pageNo").value(5));
    }
}
