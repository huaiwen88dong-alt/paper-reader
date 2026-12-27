package com.paperreader.progress.controller;
import com.paperreader.progress.service.ProgressService;
import com.paperreader.progress.dto.request.UpdateProgressRequest;
import com.paperreader.progress.dto.response.ProgressResponse;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1")
public class ProgressController {
    private final ProgressService progress;
    public ProgressController(ProgressService progress) { this.progress = progress; }
    @GetMapping("/papers/{paperId}/progress")
    public ApiResponse<ProgressResponse> get(@AuthenticationPrincipal Jwt user, @PathVariable String paperId, HttpServletRequest request) {
        return ApiResponse.success(progress.get(user.getSubject(), paperId), rid(request));
    }
    @PutMapping("/papers/{paperId}/progress")
    public ApiResponse<ProgressResponse> save(@AuthenticationPrincipal Jwt user, @PathVariable String paperId, @Valid @RequestBody UpdateProgressRequest body, HttpServletRequest request) {
        return ApiResponse.success(progress.save(user.getSubject(), paperId, body), rid(request));
    }
    private String rid(HttpServletRequest request) { return (String) request.getAttribute(RequestIdFilter.ATTRIBUTE); }
}
