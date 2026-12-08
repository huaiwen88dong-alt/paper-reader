package com.paperreader.config;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .formLogin(c -> c.disable()).httpBasic(c -> c.disable()).logout(c -> c.disable())
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> {}).authenticationEntryPoint((req, res, ex) -> error(mapper, req, res, 401, 40101, "未登录或登录凭证无效")))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> error(mapper, req, res, 401, 40101, "未登录或登录凭证无效"))
                        .accessDeniedHandler((req, res, ex) -> error(mapper, req, res, 403, 40301, "无该操作权限")))
                .build();
    }
    private void error(ObjectMapper mapper, HttpServletRequest req, HttpServletResponse res,
                       int status, int code, String message) throws IOException {
        res.setStatus(status); res.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(res.getOutputStream(), ApiResponse.failure(code, message,
                (String) req.getAttribute(RequestIdFilter.ATTRIBUTE)));
    }
}
