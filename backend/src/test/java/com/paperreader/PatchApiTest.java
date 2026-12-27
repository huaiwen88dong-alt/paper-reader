package com.paperreader;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.note.entity.Note;
import org.springframework.security.oauth2.jwt.*;
import java.time.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"app.jwt.secret=test-only-secret-at-least-32-bytes-long","spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class PatchApiTest {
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
    String token;
    @BeforeEach void setup(){
        var now=Instant.now();
        token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(),JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new com.paperreader.auth.entity.User(1L,"student","hash","学生",LocalDateTime.now()));
    }
    Paper paper(long owner,String title){var now=LocalDateTime.now();return new Paper(2L,owner,title,"作者",null,null,"a.pdf","key",5,null,"PENDING",null,"PENDING",null,1,now,now);}
    Note note(String content){var n=new Note();n.id=3L;n.userId=1L;n.paperId=2L;n.type="GENERAL";n.title="笔记";n.content=content;n.createdAt=LocalDateTime.now();n.updatedAt=n.createdAt;return n;}
    @Test void paperPartialPatchAcceptsNormalTitle() throws Exception {
        when(papers.findAccessible(2L,1L)).thenReturn(paper(1,"旧标题"),paper(1,"新标题"));
        mvc.perform(patch("/api/v1/papers/2").header("Authorization","Bearer "+token).contentType("application/json").content("{\"title\":\"新标题\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.title").value("新标题")).andExpect(jsonPath("$.data.authors").value("作者"));
        verify(papers).updateMetadata(eq(2L),eq(1L),argThat(b->b.title().equals("新标题")&&b.authors()==null),any());
    }
    @Test void notePartialPatchLeavesOtherFields() throws Exception {
        when(notes.findOwned(3L,1L)).thenReturn(note("旧内容"),note("新内容"));
        mvc.perform(patch("/api/v1/notes/3").header("Authorization","Bearer "+token).contentType("application/json").content("{\"content\":\"新内容\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").value("新内容")).andExpect(jsonPath("$.data.title").value("笔记"));
        verify(notes).update(eq(3L),eq(1L),argThat(b->b.title()==null&&b.content().equals("新内容")),any());
    }
    @Test void rejectsNullBlankAndOverlong() throws Exception {
        String[] paperBodies={"{\"title\":null}","{\"title\":\"   \"}","{\"authors\":\""+"a".repeat(501)+"\"}"};
        for(String body:paperBodies)mvc.perform(patch("/api/v1/papers/2").header("Authorization","Bearer "+token).contentType("application/json").content(body)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        String[] noteBodies={"{\"content\":null}","{\"title\":\""+"a".repeat(201)+"\"}"};
        for(String body:noteBodies)mvc.perform(patch("/api/v1/notes/3").header("Authorization","Bearer "+token).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        verify(papers,never()).updateMetadata(any(),any(),any(),any());verify(notes,never()).update(anyLong(),anyLong(),any(),any());
    }
    @Test void deniesCrossUserChangesAndUnauthenticatedRequests() throws Exception {
        when(papers.findAccessible(2L,1L)).thenReturn(paper(9,"标题"));
        mvc.perform(patch("/api/v1/papers/2").header("Authorization","Bearer "+token).contentType("application/json").content("{\"title\":\"新标题\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/notes/3").header("Authorization","Bearer "+token).contentType("application/json").content("{\"content\":\"新内容\"}")).andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/papers/2").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
    }
}
