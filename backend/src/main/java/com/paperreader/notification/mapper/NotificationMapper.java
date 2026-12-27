package com.paperreader.notification.mapper;
import com.paperreader.notification.entity.Notification;
import org.apache.ibatis.annotations.*;
import java.time.LocalDateTime;
import java.util.List;
@Mapper
public interface NotificationMapper {
    String COLUMNS="id,user_id,kind,source_type,source_id,content,read_at,created_at";
    @Insert("INSERT INTO notifications (user_id,kind,source_type,source_id,content,read_at,created_at) VALUES (#{userId},#{kind},#{sourceType},#{sourceId},#{content},#{readAt},#{createdAt})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int insert(Notification notification);
    @Select("SELECT "+COLUMNS+" FROM notifications WHERE user_id=#{userId} ORDER BY (read_at IS NULL) DESC, created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Notification> list(@Param("userId") long userId,@Param("offset") long offset,@Param("limit") int limit);
    @Select("SELECT COUNT(*) FROM notifications WHERE user_id=#{userId}")
    long count(@Param("userId") long userId);
    @Select("SELECT "+COLUMNS+" FROM notifications WHERE id=#{id} AND user_id=#{userId}")
    Notification findOwned(@Param("id") long id,@Param("userId") long userId);
    @Update("UPDATE notifications SET read_at=#{now} WHERE id=#{id} AND user_id=#{userId}")
    int markRead(@Param("id") long id,@Param("userId") long userId,@Param("now") LocalDateTime now);
    @Update("UPDATE notifications SET read_at=#{now} WHERE user_id=#{userId} AND read_at IS NULL")
    int markAllRead(@Param("userId") long userId,@Param("now") LocalDateTime now);
    @Select("SELECT COUNT(*) FROM notifications WHERE user_id=#{userId} AND read_at IS NULL")
    long unreadCount(@Param("userId") long userId);
}
