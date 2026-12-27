package com.paperreader.notification;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.group.entity.GroupMember;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.notification.entity.Notification;
import com.paperreader.notification.mapper.NotificationMapper;
import com.paperreader.notification.service.NotificationService;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class NotificationServiceTest {
    NotificationMapper notifications; UserMapper users; GroupMapper groups; NotificationService service;
    @BeforeEach void setup(){
        notifications=mock(NotificationMapper.class);users=mock(UserMapper.class);groups=mock(GroupMapper.class);
        service=new NotificationService(notifications,mock(AuthService.class),users,groups);
    }
    Notification n(long id){var n=new Notification();n.id=id;n.userId=1L;n.kind="MENTION";n.sourceType="COMMENT";
        n.sourceId=42L;n.content="爱丽丝 在评论中提到了你";n.createdAt=LocalDateTime.now();return n;}
    @Test void listsOnlyOwnNotifications(){
        when(notifications.list(1L,0L,20)).thenReturn(List.of(n(3L)));when(notifications.count(1L)).thenReturn(1L);
        var result=service.list("1",1,20);
        assertEquals(1,result.total());assertEquals(1,result.items().size());assertEquals("3",result.items().get(0).id());
        verify(notifications).list(1L,0L,20);verify(notifications).count(1L);
    }
    @Test void rejectsInvalidPagination(){
        assertThrows(BusinessException.class,()->service.list("1",0,20));
        assertThrows(BusinessException.class,()->service.list("1",1,101));
        verifyNoInteractions(notifications);
    }
    @Test void cannotMarkOthersNotificationRead(){
        assertEquals(40401,assertThrows(BusinessException.class,()->service.markRead("9","3")).getCode());
        verify(notifications,never()).markRead(anyLong(),anyLong(),any());
    }
    @Test void marksAllOwnNotificationsRead(){
        service.markAllRead("1");
        verify(notifications).markAllRead(eq(1L),any());
    }
    @Test void recordsMentionsForGroupMembers(){
        User mentioned=new User(2L,"bob","unused","鲍勃",LocalDateTime.now());
        User author=new User(1L,"alice","unused","爱丽丝",LocalDateTime.now());
        when(users.findByUsername("bob")).thenReturn(mentioned);when(users.findById(1L)).thenReturn(author);
        when(groups.membership(10L,2L)).thenReturn(new GroupMember(10L,2L,"STUDENT",LocalDateTime.now()));
        service.recordMentions(10L,5L,1L,42L,"你好 @bob 讨论一下");
        verify(notifications).insert(argThat(n->n.userId==2L&&"MENTION".equals(n.kind)&&"COMMENT".equals(n.sourceType)
                &&n.sourceId==42L&&"爱丽丝 在评论中提到了你".equals(n.content)));
    }
    @Test void doesNotNotifyAuthorSelfMention(){
        when(users.findByUsername("alice")).thenReturn(new User(1L,"alice","unused","爱丽丝",LocalDateTime.now()));
        service.recordMentions(10L,5L,1L,42L,"@alice 看看");
        verify(notifications,never()).insert(any());
    }
    @Test void ignoresNonMembersAndUnknownUsers(){
        when(users.findByUsername("bob")).thenReturn(new User(2L,"bob","unused","鲍勃",LocalDateTime.now()));
        service.recordMentions(10L,5L,1L,42L,"@bob @carol");
        verify(notifications,never()).insert(any());
    }
    @Test void dedupsCaseInsensitiveRepeatedMentions(){
        User mentioned=new User(2L,"bob","unused","鲍勃",LocalDateTime.now());
        User author=new User(1L,"alice","unused","爱丽丝",LocalDateTime.now());
        when(users.findByUsername("bob")).thenReturn(mentioned);when(users.findById(1L)).thenReturn(author);
        when(groups.membership(10L,2L)).thenReturn(new GroupMember(10L,2L,"STUDENT",LocalDateTime.now()));
        service.recordMentions(10L,5L,1L,42L,"@bob @BOB @bob");
        verify(notifications,times(1)).insert(any());
    }
    @Test void emptyContentRecordsNothing(){
        service.recordMentions(10L,5L,1L,42L,"");
        verifyNoInteractions(notifications,users,groups);
    }
}
