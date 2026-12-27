package com.paperreader.auth.controller;
import com.paperreader.auth.dto.request.LoginRequest;
import com.paperreader.auth.dto.request.RegisterRequest;
import com.paperreader.auth.dto.response.*;
import com.paperreader.auth.service.AuthService;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth=auth; }
    @PostMapping("/auth/register")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
        return ApiResponse.success(auth.register(body), (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @PostMapping("/auth/login")
    public ApiResponse<AuthResult> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        return ApiResponse.success(auth.login(body), (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @GetMapping("/users/me")
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        return ApiResponse.success(auth.currentUser(jwt.getSubject()), (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
    @PutMapping("/users/me")
    public ApiResponse<UserResponse> updateMe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody com.paperreader.auth.dto.request.UpdateDisplayNameRequest body, HttpServletRequest request) {
        return ApiResponse.success(auth.updateCurrentUser(jwt.getSubject(), body.displayName()), (String)request.getAttribute(RequestIdFilter.ATTRIBUTE));
    }
}
