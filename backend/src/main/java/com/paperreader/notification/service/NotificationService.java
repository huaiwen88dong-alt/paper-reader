package com.paperreader.notification.service;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.auth.service.AuthService;
import com.paperreader.common.exception.BusinessException;
import com.paperreader.common.page.PageResult;
import com.paperreader.group.mapper.GroupMapper;
import com.paperreader.notification.dto.response.NotificationResponse;
import com.paperreader.notification.entity.Notification;
import com.paperreader.notification.mapper.NotificationMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
@Service
public class NotificationService {
    private static final Pattern MENTION=Pattern.compile("@([A-Za-z0-9_]{3,32})");
    private final NotificationMapper notifications;
    private final AuthService auth;
    private final UserMapper users;
    private final GroupMapper groups;
    public NotificationService(NotificationMapper notifications,AuthService auth,UserMapper users,GroupMapper groups) {
        this.notifications=notifications;this.auth=auth;this.users=users;this.groups=groups;
    }
    public PageResult<NotificationResponse> list(String userId,int page,int pageSize) {
        auth.currentUser(userId);
        long uid=id(userId);
        if(page<1||pageSize<1||pageSize>100) throw error(400,40001,"分页不合法");
        return new PageResult<>(notifications.list(uid,((long)page-1)*pageSize,pageSize).stream().map(NotificationResponse::from).toList(),
                page,pageSize,notifications.count(uid));
    }
    public long unreadCount(String userId) {
        auth.currentUser(userId);
        return notifications.unreadCount(id(userId));
    }
    public NotificationResponse markRead(String userId,String notificationId) {
        auth.currentUser(userId);
        long uid=id(userId), nid=id(notificationId);
        if(notifications.findOwned(nid,uid)==null) throw error(404,40401,"通知不存在");
        notifications.markRead(nid,uid,LocalDateTime.now(ZoneOffset.UTC));
        return NotificationResponse.from(notifications.findOwned(nid,uid));
    }
    public void markAllRead(String userId) {
        auth.currentUser(userId);
        notifications.markAllRead(id(userId),LocalDateTime.now(ZoneOffset.UTC));
    }
    // 解析评论中的 @提及并落通知；任何失败都静默忽略，不影响评论发布。
    public void recordMentions(long groupId,long paperId,long authorId,long commentId,String content) {
        if(content==null||content.isEmpty()) return;
        try {
            String authorName=null;
            for(String name:uniqueMentions(content)) {
                User mentioned=users.findByUsername(name);
                if(mentioned==null||mentioned.id()==null) continue;
                if(mentioned.id()==authorId) continue;
                if(groups.membership(groupId,mentioned.id())==null) continue;
                if(authorName==null) {
                    User author=users.findById(authorId);
                    authorName=(author==null||author.displayName()==null)?"用户":author.displayName();
                }
                Notification n=new Notification();
                n.userId=mentioned.id();n.kind="MENTION";n.sourceType="COMMENT";n.sourceId=commentId;
                n.content=authorName+" 在评论中提到了你";n.readAt=null;
                n.createdAt=LocalDateTime.now(ZoneOffset.UTC);
                notifications.insert(n);
            }
        } catch(RuntimeException ignored) { /* 提及解析失败不影响评论发布 */ }
    }
    private static Set<String> uniqueMentions(String content) {
        Matcher m=MENTION.matcher(content);
        Set<String> names=new LinkedHashSet<>();
        while(m.find()) names.add(m.group(1).toLowerCase(Locale.ROOT));
        return names;
    }
    private long id(String value) {
        try {long n=Long.parseLong(value);if(n<=0)throw new NumberFormatException();return n;}
        catch(NumberFormatException ex){throw error(400,40001,"ID不合法");}
    }
    private BusinessException error(int status,int code,String message){return new BusinessException(HttpStatus.valueOf(status),code,message);}
}
