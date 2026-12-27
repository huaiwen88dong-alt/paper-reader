package com.paperreader.auth.service;
import com.paperreader.auth.dto.request.LoginRequest;
import com.paperreader.auth.dto.response.*;
import com.paperreader.auth.entity.User;
import com.paperreader.auth.mapper.UserMapper;
import com.paperreader.auth.dto.request.RegisterRequest;
import org.springframework.dao.DuplicateKeyException;
import com.paperreader.common.exception.BusinessException;
import java.time.*;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
@Service
public class AuthService {
    private final UserMapper users;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final int ttl;
    private final String dummyHash;
    public AuthService(UserMapper users, PasswordEncoder passwords, JwtEncoder encoder,
                           @Value("${app.jwt.expires-in}") int ttl) {
        if (ttl <= 0) throw new IllegalArgumentException("JWT expiry must be positive");
        this.users=users; this.passwords=passwords; this.encoder=encoder; this.ttl=ttl;
        this.dummyHash=passwords.encode(java.util.UUID.randomUUID().toString());
    }
    public UserResponse register(RegisterRequest request) {
        validatePassword(request.password());
        String username=request.username().toLowerCase(Locale.ROOT);
        if (users.findByUsername(username) != null) throw duplicate();
        LocalDateTime createdAt=LocalDateTime.now(ZoneOffset.UTC);
        try { users.insert(username, passwords.encode(request.password()), request.displayName(), createdAt); }
        catch (DuplicateKeyException ex) { throw duplicate(); }
        return response(users.findByUsername(username));
    }
    private BusinessException duplicate() {
        return new BusinessException(HttpStatus.CONFLICT,40901,"用户名已存在");
    }
    private void validatePassword(String password) {
        int bytes=password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (bytes < 8 || bytes > 72) throw new BusinessException(HttpStatus.BAD_REQUEST,40001,"密码必须为8至72字节");
    }
    public AuthResult login(LoginRequest request) {
        validatePassword(request.password());
        User user=users.findByUsername(request.username().toLowerCase(Locale.ROOT));
        boolean valid=passwords.matches(request.password(), user == null ? dummyHash : user.passwordHash());
        if (user == null || !valid) throw unauthorized();
        Instant now=Instant.now();
        var claims=JwtClaimsSet.builder().issuer("paper-reader").subject(user.id().toString())
                .issuedAt(now).expiresAt(now.plusSeconds(ttl)).build();
        String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new AuthResult(token, ttl, response(user));
    }
    public UserResponse currentUser(String userId) {
        User user;
        try { user=users.findById(Long.valueOf(userId)); }
        catch (NumberFormatException ex) { throw unauthorized(); }
        if (user == null) throw unauthorized();
        return response(user);
    }
    public UserResponse updateCurrentUser(String userId, String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.length() > 64)
            throw new BusinessException(HttpStatus.BAD_REQUEST, 40001, "显示名不合法");
        User user;
        try { user = users.findById(Long.valueOf(userId)); }
        catch (NumberFormatException ex) { throw unauthorized(); }
        if (user == null) throw unauthorized();
        users.updateDisplayName(user.id(), displayName.trim());
        return response(users.findById(user.id()));
    }
    private UserResponse response(User user) {
        return new UserResponse(user.id().toString(), user.username(), user.displayName(), user.createdAt().toInstant(ZoneOffset.UTC));
    }
    private BusinessException unauthorized() { return new BusinessException(HttpStatus.UNAUTHORIZED,40101,"账号或登录凭证无效"); }
}
