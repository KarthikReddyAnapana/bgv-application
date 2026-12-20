package com.bgv.application;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class FailedMigrationRecoveryTest {
    @Container
    static final PostgreSQLContainer<?> database = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void v4CanBeRetriedAfterResolvingDuplicatesWithoutLosingRows() throws Exception {
        String url = database.getJdbcUrl();
        String username = database.getUsername();
        String password = database.getPassword();
        Flyway initial = Flyway.configure().dataSource(url, username, password)
                .locations("classpath:db/migration/common", "classpath:db/migration/postgresql").target("3").load();
        initial.migrate();
        try (var db = DriverManager.getConnection(url, username, password); var sql = db.createStatement()) {
            sql.executeUpdate("INSERT INTO bgv_requests(id, candidate_id) VALUES ('one', 'duplicate'), ('two', 'duplicate')");
        }

        Flyway current = Flyway.configure().dataSource(url, username, password)
                .locations("classpath:db/migration/common", "classpath:db/migration/postgresql").load();
        assertThrows(FlywayException.class, current::migrate);
        try (var db = DriverManager.getConnection(url, username, password); var sql = db.createStatement()) {
            sql.executeUpdate("UPDATE bgv_requests SET candidate_id = 'resolved' WHERE id = 'two'");
        }
        current.repair();
        current.migrate();
        try (var db = DriverManager.getConnection(url, username, password); var sql = db.createStatement();
             var rows = sql.executeQuery("SELECT COUNT(*) FROM bgv_requests")) {
            assertTrue(rows.next());
            assertEquals(2, rows.getInt(1));
        }
    }
}
