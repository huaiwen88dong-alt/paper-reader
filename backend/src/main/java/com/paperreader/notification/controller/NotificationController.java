package com.paperreader.notification.controller;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import com.paperreader.notification.dto.response.NotificationResponse;
import com.paperreader.notification.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController
@RequestMapping("/api/v1")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications){this.notifications=notifications;}
    @GetMapping("/notifications")
    public ApiResponse<PageResult<NotificationResponse>> list(@AuthenticationPrincipal Jwt user,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,HttpServletRequest request){
        return ApiResponse.success(notifications.list(user.getSubject(),page,pageSize),rid(request));
    }
    @GetMapping("/notifications/unread-count")
    public ApiResponse<Map<String,Long>> unreadCount(@AuthenticationPrincipal Jwt user,HttpServletRequest request){
        return ApiResponse.success(Map.of("count",notifications.unreadCount(user.getSubject())),rid(request));
    }
    @PostMapping("/notifications/{notificationId}/read")
    public ApiResponse<NotificationResponse> markRead(@AuthenticationPrincipal Jwt user,@PathVariable String notificationId,HttpServletRequest request){
        return ApiResponse.success(notifications.markRead(user.getSubject(),notificationId),rid(request));
    }
    @PostMapping("/notifications/read-all")
    public ApiResponse<Void> markAllRead(@AuthenticationPrincipal Jwt user,HttpServletRequest request){
        notifications.markAllRead(user.getSubject());return ApiResponse.success(null,rid(request));
    }
    private String rid(HttpServletRequest request){return (String)request.getAttribute(RequestIdFilter.ATTRIBUTE);}
}
