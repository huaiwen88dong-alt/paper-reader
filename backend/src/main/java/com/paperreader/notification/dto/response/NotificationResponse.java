package com.paperreader.notification.dto.response;
import com.paperreader.notification.entity.Notification;
import java.time.*;
public record NotificationResponse(String id,String kind,String sourceType,String sourceId,String content,boolean read,Instant createdAt) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.id.toString(),n.kind,n.sourceType,
                n.sourceId==null?null:n.sourceId.toString(),n.content,n.readAt!=null,
                n.createdAt.toInstant(ZoneOffset.UTC));
    }
}
