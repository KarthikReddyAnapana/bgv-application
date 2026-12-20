package com.bgv.application;

import com.bgv.application.domain.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "BGV_TEST_DATABASE_DISPOSABLE", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class PostgresExternalTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws SQLException {
        String url = requiredEnvironment("BGV_TEST_JDBC_URL");
        String username = requiredEnvironment("BGV_TEST_DATABASE_USERNAME");
        String password = requiredEnvironment("BGV_TEST_DATABASE_PASSWORD");
        verifyEmptyTestDatabase(url, username, password);

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        registry.add("JWT_SECRET", () -> "test-only-jwt-secret-at-least-thirty-two-bytes");
        registry.add("CORS_ALLOWED_ORIGINS", () -> "https://frontend.example.test");
        registry.add("BOOTSTRAP_SUPER_ADMIN_EMAIL", () -> "bootstrap@example.test");
        registry.add("BOOTSTRAP_SUPER_ADMIN_PASSWORD", () -> "TestPassword!123");
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set for the external PostgreSQL test");
        }
        return value;
    }

    private static void verifyEmptyTestDatabase(String url, String username, String password) throws SQLException {
        if (!url.startsWith("jdbc:postgresql:")) {
            throw new IllegalArgumentException("The external test requires a PostgreSQL JDBC URL");
        }
        try (var connection = DriverManager.getConnection(url, username, password)) {
            String database = connection.getCatalog();
            if (database == null || !database.startsWith("bgv_test_") || connection.getSchema() == null) {
                throw new IllegalStateException("Use an empty disposable database named bgv_test_* with a valid schema");
            }
            // Refuse existing application tables instead of migrating or deleting anyone's data.
            try (var statement = connection.createStatement();
                 var rows = statement.executeQuery("""
                         SELECT EXISTS (
                             SELECT 1 FROM pg_catalog.pg_class
                             WHERE relnamespace = pg_catalog.to_regnamespace(current_schema())
                               AND relkind IN ('r', 'p', 'v', 'm', 'f', 'S')
                         )
                         """)) {
                if (!rows.next() || rows.getBoolean(1)) {
                    throw new IllegalStateException("The disposable database's current schema must be empty");
                }
            }
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;

    @Test
    void migrationBootstrapAndLogin() throws Exception {
        assertTrue(users.findByEmailIgnoreCase("bootstrap@example.test").isPresent());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "bootstrap@example.test", "password", "TestPassword!123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }
}
