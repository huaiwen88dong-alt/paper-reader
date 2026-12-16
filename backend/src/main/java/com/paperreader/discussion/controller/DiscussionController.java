package com.paperreader.discussion.controller;

import com.paperreader.common.page.PageQuery;
import com.paperreader.common.page.PageResult;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import com.paperreader.discussion.dto.DiscussionDto.*;
import com.paperreader.discussion.service.DiscussionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class DiscussionController {
    private static final String PAPER = "/groups/{groupId}/papers/{paperId}";
    private final DiscussionService service;

    public DiscussionController(DiscussionService service) {
        this.service = service;
    }

    private static <T> ApiResponse<T> ok(T data, HttpServletRequest req) {
        return ApiResponse.success(data, (String) req.getAttribute(RequestIdFilter.ATTRIBUTE));
    }

    @GetMapping(PAPER + "/comments")
    public ApiResponse<PageResult<Comment>> comments(@AuthenticationPrincipal Jwt user,
            @PathVariable String groupId, @PathVariable String paperId,
            @Valid @ModelAttribute PageQuery query, HttpServletRequest req) {
        return ok(service.comments(user.getSubject(), groupId, paperId, query), req);
    }

    @PostMapping(PAPER + "/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Comment> post(@AuthenticationPrincipal Jwt user,
            @PathVariable String groupId, @PathVariable String paperId,
            @Valid @RequestBody NewComment body, HttpServletRequest req) {
        return ok(service.post(user.getSubject(), groupId, paperId, body), req);
    }

    @DeleteMapping("/comments/{commentId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt user,
            @PathVariable String commentId, HttpServletRequest req) {
        service.delete(user.getSubject(), commentId);
        return ok(null, req);
    }

    @GetMapping(PAPER + "/feedback")
    public ApiResponse<PageResult<Feedback>> feedback(@AuthenticationPrincipal Jwt user,
            @PathVariable String groupId, @PathVariable String paperId,
            @Valid @ModelAttribute PageQuery query, HttpServletRequest req) {
        return ok(service.feedback(user.getSubject(), groupId, paperId, query), req);
    }

    @PostMapping(PAPER + "/feedback")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Feedback> submit(@AuthenticationPrincipal Jwt user,
            @PathVariable String groupId, @PathVariable String paperId,
            @Valid @RequestBody NewFeedback body, HttpServletRequest req) {
        return ok(service.submit(user.getSubject(), groupId, paperId, body), req);
    }
}
