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

    @Value("${app.bootstrap.admin.password:admin123}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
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
