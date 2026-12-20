package com.bgv.application.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"prod", "production", "staging"})
public class ProductionConfigurationValidator implements CommandLineRunner {

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${BOOTSTRAP_SUPER_ADMIN_EMAIL:}")
    private String bootstrapEmail;

    @Value("${BOOTSTRAP_SUPER_ADMIN_PASSWORD:}")
    private String bootstrapPassword;

    @Value("${CORS_ALLOWED_ORIGINS:}")
    private String corsOrigins;

    @Override
    public void run(String... args) {
        // Reject unsafe or incomplete hosted settings during startup.
        if (jwtSecret == null
                || jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32
                || jwtSecret.contains("ChangeThisSecretKeyForPortfolioDevelopmentOnly")) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters and must not use the development default");
        }
        if (datasourceUrl == null || !datasourceUrl.startsWith("jdbc:postgresql:")) {
            throw new IllegalStateException("Production/staging configuration requires a PostgreSQL JDBC URL");
        }
        if (corsOrigins.isBlank()) {
            throw new IllegalStateException("CORS_ALLOWED_ORIGINS must contain the HTTPS frontend origin");
        }
        for (String value : corsOrigins.split(",")) {
            java.net.URI origin = java.net.URI.create(value.trim());
            if (!"https".equalsIgnoreCase(origin.getScheme()) || origin.getHost() == null
                    || origin.getUserInfo() != null || origin.getRawQuery() != null
                    || origin.getRawFragment() != null
                    || (origin.getPath() != null && !origin.getPath().isEmpty())) {
                throw new IllegalStateException("CORS_ALLOWED_ORIGINS must contain exact HTTPS origins");
            }
        }
        if (!bootstrapEmail.isBlank() && bootstrapPassword.isBlank()
                || bootstrapEmail.isBlank() && !bootstrapPassword.isBlank()) {
            throw new IllegalStateException("Bootstrap email and password must be supplied together");
        }
    }
}
