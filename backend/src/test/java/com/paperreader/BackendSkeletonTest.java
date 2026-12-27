package com.paperreader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties = {"app.jwt.secret=test-only-secret-at-least-32-bytes-long", "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class BackendSkeletonTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.auth.mapper.UserMapper users;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.paper.mapper.PaperMapper papers;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.note.mapper.NoteMapper notes;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.group.mapper.GroupMapper groups;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.discussion.mapper.DiscussionMapper discussion;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.progress.mapper.ProgressMapper progressMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.learning.mapper.LearningMapper learningMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.annotation.mapper.AnnotationMapper annotationMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.term.mapper.TermMapper termMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.paperreader.notification.mapper.NotificationMapper notificationMapper;
    @Autowired MockMvc mvc;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;
    @Test void registerAndLogin() throws Exception {
        var user=new com.paperreader.auth.entity.User(1L,"student",passwords.encode("password123"),"学生",java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
        org.mockito.Mockito.when(users.findByUsername("student")).thenReturn(null,user,user);
        org.mockito.Mockito.when(users.findById(1L)).thenReturn(user);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/register")
                .contentType("application/json").content("{\"username\":\"Student\",\"password\":\"password123\",\"displayName\":\"学生\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        var result=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                .contentType("application/json").content("{\"username\":\"student\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.expiresIn").value(28800)).andReturn();
        String token=new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.getResponse().getContentAsString()).path("data").path("token").asText();
        mvc.perform(get("/api/v1/users/me").header("Authorization","Bearer "+token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("student"));
    }
    @Test void duplicateAccountAndWrongPassword() throws Exception {
        var user=new com.paperreader.auth.entity.User(1L,"student",passwords.encode("password123"),"学生",java.time.LocalDateTime.now());
        org.mockito.Mockito.when(users.findByUsername("student")).thenReturn(user);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/register")
                .contentType("application/json").content("{\"username\":\"student\",\"password\":\"password123\",\"displayName\":\"学生\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40901));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                .contentType("application/json").content("{\"username\":\"student\",\"password\":\"wrongpassword\"}"))
                .andExpect(status().isUnauthorized());
    }
    @Test void expiredTokenIsRejected() throws Exception {
        var now=java.time.Instant.now();
        var claims=org.springframework.security.oauth2.jwt.JwtClaimsSet.builder().issuer("paper-reader").subject("1")
                .issuedAt(now.minusSeconds(7200)).expiresAt(now.minusSeconds(3600)).build();
        String token=encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                org.springframework.security.oauth2.jwt.JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(),claims)).getTokenValue();
        mvc.perform(get("/api/v1/users/me").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
    }
    @Test void forgedTokenIsRejected() throws Exception {
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer forged-token"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40101));
    }
    @Test void unknownUserCannotLogin() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                .contentType("application/json").content("{\"username\":\"student\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40101));
    }
    @Test void protectedEndpointReturnsContract401() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(header().exists("X-Request-Id"));
    }
    @Test void invalidRegistrationAndUtf8PasswordLimit() throws Exception {
        String[] bodies={"{\"username\":\"x\",\"password\":\"password123\",\"displayName\":\"学生\"}",
                "{\"username\":\"student\",\"password\":\""+"中".repeat(25)+"\",\"displayName\":\"学生\"}",
                "{\"username\":\"student\",\"password\":\"password123\",\"displayName\":\" \"}"};
        for(String body:bodies)mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/register").contentType("application/json").content(body)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
        org.mockito.Mockito.verify(users,org.mockito.Mockito.never()).insert(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
    }
}
