package com.mamr.management_portal_backend.auth.business.service;

import com.mamr.management_portal_backend.auth.persistence.model.Role;
import com.mamr.management_portal_backend.auth.persistence.model.User;
import com.mamr.management_portal_backend.auth.persistence.repository.UserRepository;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class PortalAdminInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap.admin.username:admin}")
    private String adminUsername;

    @Value("${app.bootstrap.admin.password:}")
    private String adminPassword;

    @Value("${app.bootstrap.admin.min-password-length:10}")
    private int minPasswordLength;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }

        if (adminUsername == null || adminUsername.isBlank()) {
            throw new IllegalStateException("app.bootstrap.admin.username must be configured for initial admin bootstrap");
        }
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalStateException("app.bootstrap.admin.password (PORTAL_ADMIN_PASSWORD) must be configured for initial admin bootstrap");
        }
        if (adminPassword.length() < minPasswordLength) {
            throw new IllegalStateException("app.bootstrap.admin.password must be at least " + minPasswordLength + " characters");
        }

        User admin = User.builder()
                .id(UuidV7Generator.next())
                .username(adminUsername.trim())
                .passwordHash(passwordEncoder.encode(adminPassword))
                .fullName("Portal Administrator")
                .role(Role.ADMIN)
                .enabled(true)
                .locked(false)
                .authVersion(1)
                .build();

        userRepository.save(admin);
        log.info("Seeded initial portal ADMIN user '{}'", admin.getUsername());
    }
}
