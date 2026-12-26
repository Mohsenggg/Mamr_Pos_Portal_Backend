package com.mamr.management_portal_backend.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mamr.management_portal_backend.auth.business.security.LoginRateLimiter;
import com.mamr.management_portal_backend.auth.business.service.PortalAdminInitializer;
import com.mamr.management_portal_backend.auth.persistence.model.Role;
import com.mamr.management_portal_backend.auth.persistence.model.User;
import com.mamr.management_portal_backend.auth.persistence.repository.UserRepository;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAndAuthHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    private User testAdmin;
    private String initialPassword;

    @BeforeEach
    void setUp() {
        loginRateLimiter.clearAll();
        initialPassword = "InitialPass#12345";
        testAdmin = userRepository.saveAndFlush(User.builder()
                .id(UuidV7Generator.next())
                .username("audit_admin_" + UUID.randomUUID().toString().substring(0, 8))
                .passwordHash(passwordEncoder.encode(initialPassword))
                .fullName("Audit Test Admin")
                .role(Role.ADMIN)
                .enabled(true)
                .locked(false)
                .authVersion(1)
                .build());
    }

    @AfterEach
    void tearDown() {
        loginRateLimiter.clearAll();
        if (testAdmin != null && testAdmin.getId() != null) {
            userRepository.deleteById(testAdmin.getId());
        }
    }

    @Test
    void nonApiPathIsDeniedByFallbackSecurityChain() throws Exception {
        mockMvc.perform(get("/non-api-internal-probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void changePasswordRevokesOldJwtAndIssuesValidNewJwt() throws Exception {
        String originalToken = loginAndExtractToken(testAdmin.getUsername(), initialPassword, "10.10.0.1");

        String newPassword = "RotatedPassword#9876";
        MvcResult changeResult = mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + originalToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", initialPassword,
                                "newPassword", newPassword
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        JsonNode body = objectMapper.readTree(changeResult.getResponse().getContentAsString());
        String rotatedToken = body.get("token").asText();
        assertThat(rotatedToken).isNotEqualTo(originalToken);

        // Old token must be rejected due to incremented auth_version
        mockMvc.perform(get("/api/branches")
                        .header("Authorization", "Bearer " + originalToken))
                .andExpect(status().isUnauthorized());

        // New token must succeed
        mockMvc.perform(get("/api/branches")
                        .header("Authorization", "Bearer " + rotatedToken))
                .andExpect(status().isOk());

        // Logout-all must revoke the rotated token immediately
        mockMvc.perform(post("/api/auth/logout-all")
                        .header("Authorization", "Bearer " + rotatedToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/branches")
                        .header("Authorization", "Bearer " + rotatedToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginRateLimiterBlocksRepeatedFailedAttemptsWith429() throws Exception {
        String ip = "10.20.30.40";
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setRemoteAddr(ip);
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", testAdmin.getUsername(),
                                    "password", "WrongPassword!" + i
                            ))))
                    .andExpect(status().isUnauthorized());
        }

        // 11th attempt must be rate limited even with the correct password
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr(ip);
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", testAdmin.getUsername(),
                                "password", initialPassword
                        ))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
    }

    @Test
    void portalAdminInitializerFailsFastWhenBootstrapPasswordMissingOrWeak() {
        UserRepository mockRepo = mock(UserRepository.class);
        when(mockRepo.count()).thenReturn(0L);

        PortalAdminInitializer initializer = new PortalAdminInitializer(mockRepo, passwordEncoder);
        ReflectionTestUtils.setField(initializer, "adminUsername", "admin");
        ReflectionTestUtils.setField(initializer, "adminPassword", "");
        ReflectionTestUtils.setField(initializer, "minPasswordLength", 10);

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PORTAL_ADMIN_PASSWORD");

        ReflectionTestUtils.setField(initializer, "adminPassword", "short123");
        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 10 characters");
    }

    private String loginAndExtractToken(String username, String password, String ip) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr(ip);
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
