package com.paperreader.group;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.group.entity.*;
import com.paperreader.group.dto.response.*;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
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
class GroupApiTest {
    @MockitoBean UserMapper users;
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
    @MockitoBean PaperMapper papers;
    @MockitoBean NoteMapper notes;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    String auth;
    @BeforeEach void setup(){
        var now=Instant.now();auth="Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"mentor","hash","导师",LocalDateTime.now()));
    }
    void role(String role){when(groups.membership(2L,1L)).thenReturn(new GroupMember(2L,1L,role,LocalDateTime.now()));}
    void paper(long owner){var now=LocalDateTime.now();when(papers.findAccessible(4L,1L)).thenReturn(new Paper(4L,owner,"论文",null,null,null,"a.pdf","key",5,null,"PENDING",null,"PENDING",null,1,now,now));}
    @Test void createsGroupAndMentor() throws Exception {
        when(groups.insert(any())).thenAnswer(i->{ResearchGroup g=i.getArgument(0);g.id=2L;return 1;});
        mvc.perform(post("/api/v1/groups").header("Authorization",auth).contentType("application/json").content("{\"name\":\"研究组\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.id").value("2"))
                .andExpect(jsonPath("$.data.myRole").value("MENTOR")).andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(groups).insertMember(argThat(m->m.userId()==1L&&m.groupId()==2L&&m.role().equals("MENTOR")));
    }
    @Test void listsOwnGroupsAndMemberOnlyDetails() throws Exception {
        var now=LocalDateTime.now();
        when(groups.list(1L,0L,20)).thenReturn(List.of(new GroupResponse("2","组",null,"STUDENT",now.toInstant(ZoneOffset.UTC))));when(groups.count(1L)).thenReturn(1L);
        mvc.perform(get("/api/v1/groups").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        role("STUDENT");var group=new ResearchGroup();group.id=2L;group.name="组";group.createdAt=now;when(groups.find(2L)).thenReturn(group);
        mvc.perform(get("/api/v1/groups/2").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.data.myRole").value("STUDENT"));
        when(groups.members(2L,0L,20)).thenReturn(List.of());
        mvc.perform(get("/api/v1/groups/2/members").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
    }
    @Test void nonmembersAndUnauthenticatedRequestsAreRejected() throws Exception {
        for(String url:List.of("/api/v1/groups/2","/api/v1/groups/2/members","/api/v1/groups/2/papers"))
            mvc.perform(get(url).header("Authorization",auth)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/groups")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/groups").contentType("application/json").content("{\"name\":\"组\"}")).andExpect(status().isUnauthorized());
    }
    @Test void mentorAddsStudentAndDuplicateIs409() throws Exception {
        role("MENTOR");when(users.findByUsername("student")).thenReturn(new User(3L,"student","hash","学生",LocalDateTime.now()));
        mvc.perform(post("/api/v1/groups/2/members").header("Authorization",auth).contentType("application/json").content("{\"username\":\"student\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.userId").value("3")).andExpect(jsonPath("$.data.role").value("STUDENT"));
        when(groups.membership(2L,3L)).thenReturn(new GroupMember(2L,3L,"STUDENT",LocalDateTime.now()));
        mvc.perform(post("/api/v1/groups/2/members").header("Authorization",auth).contentType("application/json").content("{\"username\":\"student\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40901));
    }
    @Test void studentsCannotManageMembersOrPublications() throws Exception {
        role("STUDENT");
        mvc.perform(post("/api/v1/groups/2/members").header("Authorization",auth).contentType("application/json").content("{\"username\":\"student\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/groups/2/papers").header("Authorization",auth).contentType("application/json").content("{\"paperId\":\"4\"}")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/groups/2/papers/4").header("Authorization",auth)).andExpect(status().isForbidden());
        verify(groups,never()).publish(any());verify(groups,never()).withdraw(anyLong(),anyLong(),any());
    }
    @Test void publishDuplicateRepublishAndWithdraw() throws Exception {
        role("MENTOR");paper(1L);
        mvc.perform(post("/api/v1/groups/2/papers").header("Authorization",auth).contentType("application/json").content("{\"paperId\":\"4\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.paper.id").value("4")).andExpect(jsonPath("$.data.publishedBy").value("1"));
        var now=LocalDateTime.now();when(groups.publication(2L,4L)).thenReturn(new GroupPaper(2L,4L,1L,now,null));
        mvc.perform(post("/api/v1/groups/2/papers").header("Authorization",auth).contentType("application/json").content("{\"paperId\":\"4\"}")).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/groups/2/papers/4").header("Authorization",auth)).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("\"data\":null")));
        verify(groups).withdraw(eq(2L),eq(4L),any());
        when(groups.publication(2L,4L)).thenReturn(new GroupPaper(2L,4L,1L,now,now));
        mvc.perform(post("/api/v1/groups/2/papers").header("Authorization",auth).contentType("application/json").content("{\"paperId\":\"4\"}")).andExpect(status().isCreated());verify(groups).republish(any());
    }
    @Test void paperListUsesGroupSearchAndPaging() throws Exception {
        role("STUDENT");paper(1L);when(groups.papers(2L,"%方法%",0L,20)).thenReturn(List.of(new GroupPaper(2L,4L,1L,LocalDateTime.now(),null)));when(groups.countPapers(2L,"%方法%")).thenReturn(1L);
        mvc.perform(get("/api/v1/groups/2/papers").param("q","方法").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].groupId").value("2")).andExpect(jsonPath("$.data.total").value(1));
    }
    @Test void rejectsInvalidParametersAndOtherOwnersPaper() throws Exception {
        mvc.perform(post("/api/v1/groups").header("Authorization",auth).contentType("application/json").content("{\"name\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/groups?pageSize=101").header("Authorization",auth)).andExpect(status().isBadRequest());
        role("MENTOR");paper(9L);
        mvc.perform(post("/api/v1/groups/2/papers").header("Authorization",auth).contentType("application/json").content("{\"paperId\":\"4\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/groups/2/members").header("Authorization",auth).contentType("application/json").content("{\"username\":\"student\",\"role\":\"MENTOR\"}")).andExpect(status().isBadRequest());
    }
}
