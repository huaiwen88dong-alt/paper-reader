package com.paperreader.notification.entity;
import java.time.LocalDateTime;
/** 仅用于持久化，不直接作为接口响应。 */
public class Notification {
    public Long id, userId, sourceId;
    public String kind, sourceType, content;
    public LocalDateTime readAt, createdAt;
}
