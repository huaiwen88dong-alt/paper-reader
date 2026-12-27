package com.paperreader.notification;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.note.mapper.NoteMapper;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.discussion.mapper.DiscussionMapper;
import com.paperreader.progress.mapper.ProgressMapper;
import com.paperreader.learning.mapper.LearningMapper;
import com.paperreader.annotation.mapper.AnnotationMapper;
import com.paperreader.term.mapper.TermMapper;
import com.paperreader.notification.mapper.NotificationMapper;
import com.paperreader.notification.entity.Notification;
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
class NotificationApiTest {
    @MockitoBean UserMapper users;
    @MockitoBean PaperMapper papers;
    @MockitoBean NoteMapper notes;
    @MockitoBean GroupMapper groups;
    @MockitoBean DiscussionMapper discussion;
    @MockitoBean ProgressMapper progressMapper;
    @MockitoBean LearningMapper learningMapper;
    @MockitoBean AnnotationMapper annotationMapper;
    @MockitoBean TermMapper termMapper;
    @MockitoBean NotificationMapper notifications;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    String authorization;
    @BeforeEach void setup(){
        var now=Instant.now();
        authorization="Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("paper-reader").subject("1").issuedAt(now).expiresAt(now.plusSeconds(600)).build())).getTokenValue();
        when(users.findById(1L)).thenReturn(new User(1L,"student","unused-hash","学生",LocalDateTime.now()));
    }
    Notification notification(){var n=new Notification();n.id=3L;n.userId=1L;n.kind="MENTION";n.sourceType="COMMENT";
        n.sourceId=42L;n.content="爱丽丝 在评论中提到了你";n.createdAt=LocalDateTime.now();return n;}
    @Test void listsNotificationsForCurrentUser() throws Exception {
        when(notifications.list(1L,0L,20)).thenReturn(List.of(notification()));when(notifications.count(1L)).thenReturn(1L);
        mvc.perform(get("/api/v1/notifications").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("3"))
                .andExpect(jsonPath("$.data.items[0].kind").value("MENTION"))
                .andExpect(jsonPath("$.data.items[0].read").value(false))
                .andExpect(jsonPath("$.data.total").value(1));
        verify(notifications).list(1L,0L,20);
    }
    @Test void returnsUnreadCount() throws Exception {
        when(notifications.unreadCount(1L)).thenReturn(5L);
        mvc.perform(get("/api/v1/notifications/unread-count").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.count").value(5));
        verify(notifications).unreadCount(1L);
    }
    @Test void ownerMarksSingleNotificationRead() throws Exception {
        when(notifications.findOwned(7L,1L)).thenReturn(notification());
        mvc.perform(post("/api/v1/notifications/7/read").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value("3"));
        verify(notifications).markRead(eq(7L),eq(1L),any());
    }
    @Test void guessingOthersNotificationReturns404() throws Exception {
        mvc.perform(post("/api/v1/notifications/99/read").header("Authorization",authorization))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40401));
        verify(notifications,never()).markRead(anyLong(),anyLong(),any());
    }
    @Test void marksAllReadAndReturnsNullData() throws Exception {
        mvc.perform(post("/api/v1/notifications/read-all").header("Authorization",authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"data\":null")));
        verify(notifications).markAllRead(eq(1L),any());
    }
    @Test void rejectsUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/notifications/unread-count")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/notifications/99/read")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/notifications/read-all")).andExpect(status().isUnauthorized());
        verifyNoInteractions(notifications);
    }
}
