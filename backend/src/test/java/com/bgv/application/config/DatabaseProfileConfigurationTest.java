package com.bgv.application.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseProfileConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withPropertyValues(
                    "DATABASE_JDBC_URL=jdbc:postgresql://localhost:5432/example",
                    "DATABASE_USERNAME=test",
                    "DATABASE_PASSWORD=test");

    @Test
    void defaultsToPostgres() {
        context.run(application -> {
            assertEquals("jdbc:postgresql://localhost:5432/example",
                    application.getEnvironment().getProperty("spring.datasource.url"));
            assertEquals("org.postgresql.Driver",
                    application.getEnvironment().getProperty("spring.datasource.driver-class-name"));
        });
    }

    @Test
    void productionUsesPostgres() {
        context.withPropertyValues("spring.profiles.active=prod").run(application -> {
            assertEquals("jdbc:postgresql://localhost:5432/example",
                    application.getEnvironment().getProperty("spring.datasource.url"));
            assertEquals("org.postgresql.Driver",
                    application.getEnvironment().getProperty("spring.datasource.driver-class-name"));
        });
    }

    @Test
    void productionValidatorRequiresPostgresUrl() {
        ProductionConfigurationValidator validator = new ProductionConfigurationValidator();
        ReflectionTestUtils.setField(validator, "jwtSecret", "test-only-jwt-secret-at-least-thirty-two-bytes");
        ReflectionTestUtils.setField(validator, "corsOrigins", "https://frontend.example.test");
        ReflectionTestUtils.setField(validator, "bootstrapEmail", "");
        ReflectionTestUtils.setField(validator, "bootstrapPassword", "");
        ReflectionTestUtils.setField(validator, "datasourceUrl", "jdbc:mysql://localhost/example");
        assertThrows(IllegalStateException.class, validator::run);
        ReflectionTestUtils.setField(validator, "datasourceUrl", "jdbc:postgresql://localhost/example");
        validator.run();
    }
}
