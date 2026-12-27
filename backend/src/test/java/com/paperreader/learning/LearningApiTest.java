package com.paperreader.learning;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.progress.mapper.ProgressMapper;
import com.paperreader.learning.mapper.LearningMapper;
import com.paperreader.learning.entity.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import java.time.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;
@SpringBootTest(properties={"app.jwt.secret=test-only-secret-at-least-32-bytes-long","spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class LearningApiTest {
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
    Question question(){Question q=new Question();q.id=3L;q.userId=1L;q.paperId=2L;q.content="如何理解这个方法？";q.status="OPEN";q.createdAt=LocalDateTime.now();q.updatedAt=q.createdAt;return q;}
    @Test void createQuestionDefaultsOpenAndRequiresAccess() throws Exception {
        allowPaper();when(learning.insertQuestion(any())).thenAnswer(i->{Question q=i.getArgument(0);q.id=3L;return 1;});
        mvc.perform(post("/api/v1/papers/2/questions").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"如何理解这个方法？\",\"pageNo\":4}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.id").value("3")).andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.pageNo").value(4));
        verify(learning).insertQuestion(argThat(q->q.userId==1L&&q.paperId==2L&&"OPEN".equals(q.status)));
        // 无访问权
        mvc.perform(post("/api/v1/papers/3/questions").header("Authorization",authorization).contentType("application/json").content("{\"content\":\"问题\"}"))
                .andExpect(status().isNotFound());
    }
    @Test void listFiltersByStatusAndGuessingOthersIs404() throws Exception {
        when(learning.listQuestions(2L,1L,null,0L,20)).thenReturn(List.of(question()));when(learning.countQuestions(2L,1L,null)).thenReturn(1L);
        mvc.perform(get("/api/v1/papers/2/questions").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1)).andExpect(jsonPath("$.data.total").value(1));
        verify(learning).listQuestions(2L,1L,null,0L,20);
        // 猜测他人问题 ID
        mvc.perform(patch("/api/v1/questions/99").header("Authorization",authorization).contentType("application/json").content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        verify(learning,never()).updateQuestion(anyLong(),anyLong(),any(),any());
    }
    @Test void updateStatusAndDelete() throws Exception {
        Question resolved = question(); resolved.status = "RESOLVED";
        when(learning.findQuestion(3L,1L)).thenReturn(question(), resolved);
        mvc.perform(patch("/api/v1/questions/3").header("Authorization",authorization).contentType("application/json").content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("RESOLVED"));
        verify(learning).updateQuestion(eq(3L),eq(1L),any(),any());
        mvc.perform(delete("/api/v1/questions/3").header("Authorization",authorization)).andExpect(status().isOk());
        verify(learning).deleteQuestion(3L,1L);
        // 非法状态
        mvc.perform(patch("/api/v1/questions/3").header("Authorization",authorization).contentType("application/json").content("{\"status\":\"INVALID\"}"))
                .andExpect(status().isBadRequest());
    }
    @Test void preferenceDefaultsAndSaveValidatesTags() throws Exception {
        mvc.perform(get("/api/v1/papers/2/preference").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.favorite").value(false)).andExpect(jsonPath("$.data.tags.length()").value(0));
        allowPaper();when(learning.upsertPreference(any())).thenReturn(1);
        mvc.perform(put("/api/v1/papers/2/preference").header("Authorization",authorization).contentType("application/json").content("{\"favorite\":true,\"tags\":[\"方法\",\"综述\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.favorite").value(true)).andExpect(jsonPath("$.data.tags.length()").value(2));
        verify(learning).upsertPreference(argThat(p->p.favorite&&p.userId==1L&&p.paperId==2L));
        // 超过 10 个标签
        String many="[\""+String.join("\",\"", Collections.nCopies(11,"x"))+"\"]";
        mvc.perform(put("/api/v1/papers/2/preference").header("Authorization",authorization).contentType("application/json").content("{\"favorite\":true,\"tags\":"+many+"}"))
                .andExpect(status().isBadRequest());
    }
    @Test void exportReturnsMarkdownOfOwnRecords() throws Exception {
        when(learning.paperTitle(2L)).thenReturn("我的论文");
        when(learning.exportRecordCount(2L,1L)).thenReturn(1L);
        when(learning.exportNotes(2L,1L)).thenReturn(List.of(Map.of("type","GENERAL","page_no",3,"title","标题","content","笔记内容")));
        when(learning.exportPairs(2L,1L)).thenReturn(List.of(Map.of("question","问题","answer","答案","aid",7L)));
        when(learning.exportCitations(7L)).thenReturn(List.of(Map.of("citation_no",1,"page_no",2,"excerpt","原文片段")));
        when(learning.exportQuestions(2L,1L)).thenReturn(List.of(Map.of("status","OPEN","content","待解决","page_no",1)));
        mvc.perform(get("/api/v1/papers/2/reading-export").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/markdown"))
                .andExpect(content().string(containsString("我的论文"))).andExpect(content().string(containsString("笔记内容")))
                .andExpect(content().string(containsString("待解决")));
    }
    @Test void exportWithoutRecordsIs404() throws Exception {
        when(learning.paperTitle(2L)).thenReturn("我的论文");
        when(learning.exportRecordCount(2L,1L)).thenReturn(0L);
        mvc.perform(get("/api/v1/papers/2/reading-export").header("Authorization",authorization))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
    }
}
