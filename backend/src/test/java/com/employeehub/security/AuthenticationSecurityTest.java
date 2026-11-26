package com.employeehub.security;

import com.employeehub.user.AppUser;
import com.employeehub.user.AppUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.auth.login-throttle.max-failures=2",
        "app.auth.login-throttle.window-seconds=60",
        "app.auth.login-throttle.lockout-seconds=1"
})
@AutoConfigureMockMvc
@Transactional
class AuthenticationSecurityTest {
    private static final String PASSWORD = "synthetic-password-for-tests";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtService jwtService;

    @Test
    void repeatedFailuresAreThrottledAndLoginRecoversAfterLockout() throws Exception {
        AppUser user = createUser("throttle@example.test", AppUser.Role.SUPER_ADMIN);
        String body = loginBody(user.getEmail(), "incorrect-password");

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(user.getEmail(), PASSWORD)))
                .andExpect(status().isTooManyRequests());

        Thread.sleep(1_100);
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(user.getEmail(), PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void logoutRevokesIssuedToken() throws Exception {
        AppUser user = createUser("logout@example.test", AppUser.Role.SUPER_ADMIN);
        String token = authenticate(user.getEmail());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void disablingAccountInvalidatesPreviouslyIssuedToken() throws Exception {
        AppUser user = createUser("disabled@example.test", AppUser.Role.SUPER_ADMIN);
        String token = authenticate(user.getEmail());
        user.setEnabled(false);
        users.saveAndFlush(user);

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleChangeImmediatelyChangesAuthorizationForExistingToken() throws Exception {
        AppUser user = createUser("role-change@example.test", AppUser.Role.SUPER_ADMIN);
        String token = authenticate(user.getEmail());
        user.setRole(AppUser.Role.VIEWER);
        users.saveAndFlush(user);

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidSignatureAndExpiredTokenAreRejected() throws Exception {
        AppUser user = createUser("jwt-check@example.test", AppUser.Role.SUPER_ADMIN);
        String token = jwtService.issue(user);
        String[] segments = token.split("\\.");
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"attacker@example.test\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String tamperedToken = segments[0] + "." + tamperedPayload + "." + segments[2];
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isForbidden());

        JwtService shortLivedService = new JwtService(
                Base64.getEncoder().encodeToString(new byte[32]), 1);
        String expiredToken = shortLivedService.issue(user);
        Thread.sleep(10);
        assertThrows(JwtException.class, () -> shortLivedService.isValid(
                expiredToken, user.getEmail(), user.getTokenVersion()));
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void jwtSigningConfigurationRejectsWeakKeysAndNonPositiveExpiry() {
        assertThrows(IllegalArgumentException.class,
                () -> new JwtService(Base64.getEncoder().encodeToString(new byte[16]), 60_000));
        assertThrows(IllegalArgumentException.class,
                () -> new JwtService(Base64.getEncoder().encodeToString(new byte[32]), 0));
    }

    private AppUser createUser(String email, AppUser.Role role) {
        AppUser user = new AppUser("Synthetic Test User", email, passwordEncoder.encode(PASSWORD), role);
        return users.saveAndFlush(user);
    }

    private String authenticate(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("token").asText();
    }

    private String loginBody(String email, String password) {
        try {
            return objectMapper.writeValueAsString(new LoginRequest(email, password));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not encode synthetic test login.", exception);
        }
    }

    private record LoginRequest(String email, String password) {}
}
