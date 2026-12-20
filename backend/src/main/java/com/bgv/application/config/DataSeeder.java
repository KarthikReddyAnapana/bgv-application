package com.bgv.application.config;

import com.bgv.application.domain.entity.Organization;
import com.bgv.application.domain.entity.User;
import com.bgv.application.domain.enums.UserRole;
import com.bgv.application.domain.repository.OrganizationRepository;
import com.bgv.application.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${BOOTSTRAP_SUPER_ADMIN_EMAIL:}")
    private String bootstrapEmail;

    @Value("${BOOTSTRAP_SUPER_ADMIN_PASSWORD:}")
    private String bootstrapPassword;

    @Override
    @Transactional
    public void run(String... args) {
        if (!bootstrapEmail.isBlank() || !bootstrapPassword.isBlank()) {
            if (bootstrapEmail.isBlank() || bootstrapPassword.isBlank()) {
                throw new IllegalStateException("Bootstrap email and password must be supplied together");
            }
            int bytes = bootstrapPassword.getBytes(StandardCharsets.UTF_8).length;
            if (bytes < 12 || bytes > 72) {
                throw new IllegalStateException("Bootstrap password must contain 12 to 72 UTF-8 bytes");
            }
        }

        // Never reset existing accounts or overwrite passwords on application restart.
        if (userRepository.count() > 0) {
            return;
        }
        if (bootstrapEmail.isBlank()) {
            throw new IllegalStateException("An empty database requires bootstrap credentials");
        }

        Organization org = Organization.builder().name("Demo Corp").build();
        organizationRepository.save(org);

        userRepository.save(user(bootstrapEmail.trim(), "Initial", "Super Admin",
                UserRole.SUPER_ADMIN, org.getId(), bootstrapPassword));
    }

    private User user(String email, String first, String last, UserRole role, String orgId, String password) {
        return User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .firstName(first)
                .lastName(last)
                .role(role)
                .organizationId(orgId)
                .enabled(true)
                .build();
    }
}
