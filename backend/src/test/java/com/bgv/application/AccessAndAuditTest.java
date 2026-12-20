package com.bgv.application;

import com.bgv.application.domain.entity.Organization;
import com.bgv.application.domain.entity.User;
import com.bgv.application.domain.enums.UserRole;
import com.bgv.application.domain.repository.OrganizationRepository;
import com.bgv.application.domain.repository.UserRepository;
import com.bgv.application.repository.BgvRequestHistoryRepository;
import com.bgv.application.repository.BgvRequestRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccessAndAuditTest {
    @Container
    static final PostgreSQLContainer<?> database = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired OrganizationRepository organizations;
    @Autowired UserRepository users;
    @Autowired BgvRequestRepository requests;
    @Autowired BgvRequestHistoryRepository history;
    @Autowired PasswordEncoder passwords;

    @BeforeEach
    void reset() {
        history.deleteAll();
        requests.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    private User user(String email, UserRole role, Organization org, String ps) {
        return users.save(User.builder().email(email).passwordHash(passwords.encode("TestPassword!123"))
                .firstName("Test").lastName("User").role(role).organizationId(org.getId())
                .psNumber(ps).enabled(true).build());
    }

    private String login(String email) throws Exception {
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "TestPassword!123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data").path("token").asText();
    }

    private String request(String token, String ps, String candidate) throws Exception {
        Map<String, Object> body = Map.ofEntries(
                Map.entry("psNumber", ps), Map.entry("requestedByName", "Test PM"),
                Map.entry("rrNumber", 1), Map.entry("employeeType", "YET_TO_JOIN"),
                Map.entry("candidateId", candidate), Map.entry("resourceName", "Resource"),
                Map.entry("resourceType", "EXTERNAL"), Map.entry("geoRegion", "APAC"),
                Map.entry("country", "INDIA"), Map.entry("status", "PENDING"),
                Map.entry("bgvInitiatedBy", "Test PM"), Map.entry("onboardingType", "REGULAR_REQUEST"),
                Map.entry("requestSubmittedOn", "2020-01-01"), Map.entry("userRole", "PM"));
        String response = mvc.perform(post("/api/bgv-requests").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data").path("id").asText();
    }

    @Test
    void rolesAndTenantScopeAndBulkRollback() throws Exception {
        Organization first = organizations.save(Organization.builder().name("First").build());
        Organization second = organizations.save(Organization.builder().name("Second").build());
        user("pm1@example.test", UserRole.PM, first, "1001");
        user("pm2@example.test", UserRole.PM, second, "1002");
        user("admin@example.test", UserRole.PMO_ADMIN, first, null);
        user("unsupported@example.test", UserRole.CANDIDATE, first, null);
        String pm1 = login("pm1@example.test");
        String pm2 = login("pm2@example.test");
        String admin = login("admin@example.test");
        String unsupported = login("unsupported@example.test");
        String firstId = request(pm1, "1001", "candidate-one");
        String secondId = request(pm2, "1002", "candidate-two");

        mvc.perform(get("/api/bgv-requests").header("Authorization", "Bearer " + unsupported))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/bgv-requests/" + secondId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/bgv-requests/ps/1002").header("Authorization", "Bearer " + pm1))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/bgv-requests/history/candidate/candidate-two").header("Authorization", "Bearer " + pm1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        long countBefore = history.count();
        mvc.perform(post("/api/bgv-requests/bulk-status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("requestIds", new String[]{firstId, secondId},
                                "status", "APPROVED", "comment", "reviewed"))))
                .andExpect(status().isForbidden());
        assertEquals(countBefore, history.count());
        assertEquals("PENDING", requests.findById(firstId).orElseThrow().getStatus());
        mvc.perform(post("/api/bgv-requests/bulk-status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("requestIds", new String[]{firstId},
                                "status", "APPROVED", "comment", "reviewed"))))
                .andExpect(status().isOk());
        assertEquals(countBefore + 1, history.count());
    }

    @Test
    void disabledUserAndUnauthenticatedRequestAreRejected() throws Exception {
        Organization org = organizations.save(Organization.builder().name("First").build());
        User account = user("pm@example.test", UserRole.PM, org, "1001");
        String token = login(account.getEmail());
        account.setEnabled(false);
        users.saveAndFlush(account);
        mvc.perform(get("/api/bgv-requests").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", account.getEmail(), "password", "TestPassword!123"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void identifiersAreRequiredForNewRequestsAndCannotBeRemoved() throws Exception {
        Organization org = organizations.save(Organization.builder().name("First").build());
        user("pm@example.test", UserRole.PM, org, "1001");
        user("admin@example.test", UserRole.PMO_ADMIN, org, null);
        String pm = login("pm@example.test");
        String admin = login("admin@example.test");

        Map<String, Object> input = new HashMap<>(Map.ofEntries(
                Map.entry("psNumber", "1001"), Map.entry("requestedByName", "Test PM"),
                Map.entry("rrNumber", 1), Map.entry("employeeType", "YET_TO_JOIN"),
                Map.entry("resourceName", "Resource"), Map.entry("resourceType", "EXTERNAL"),
                Map.entry("geoRegion", "APAC"), Map.entry("country", "INDIA"),
                Map.entry("status", "PENDING"), Map.entry("bgvInitiatedBy", "Test PM"),
                Map.entry("onboardingType", "REGULAR_REQUEST"),
                Map.entry("requestSubmittedOn", "2020-01-01"), Map.entry("userRole", "PM")));
        mvc.perform(post("/api/bgv-requests").header("Authorization", "Bearer " + pm)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Candidate ID is required for YET_TO_JOIN"));
        input.put("employeeType", "LTIM_ASSOCIATES");
        input.put("resourcePsNo", " ");
        mvc.perform(post("/api/bgv-requests").header("Authorization", "Bearer " + pm)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Resource PS number is required for LTIM_ASSOCIATES"));
        assertEquals(0, requests.count());
        assertEquals(0, history.count());

        input.put("employeeType", "YET_TO_JOIN");
        input.remove("resourcePsNo");
        input.put("candidateId", "candidate-one");
        String response = mvc.perform(post("/api/bgv-requests").header("Authorization", "Bearer " + pm)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = json.readTree(response).path("data").path("id").asText();
        input.put("candidateId", " ");
        mvc.perform(put("/api/bgv-requests/" + id).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest());
        assertEquals("candidate-one", requests.findById(id).orElseThrow().getCandidateId());

        var legacy = requests.findById(id).orElseThrow();
        legacy.setCandidateId(null);
        requests.saveAndFlush(legacy);
        mvc.perform(put("/api/bgv-requests/" + id).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isOk());
    }

    @Test
    void provisioningIsRoleRestrictedAndDoesNotExposePasswords() throws Exception {
        Organization first = organizations.save(Organization.builder().name("First").build());
        Organization second = organizations.save(Organization.builder().name("Second").build());
        user("pmo@example.test", UserRole.PMO_ADMIN, first, null);
        user("other@example.test", UserRole.PM, second, "2001");
        String pmo = login("pmo@example.test");
        Map<String, Object> input = Map.of("email", "new@example.test", "password", "TestPassword!123",
                "firstName", "New", "lastName", "PM", "role", "PM", "psNumber", "1001");
        mvc.perform(post("/api/users").header("Authorization", "Bearer " + pmo)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.organizationId").value(first.getId()));
        mvc.perform(post("/api/users").header("Authorization", "Bearer " + pmo)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
        mvc.perform(post("/api/users").header("Authorization", "Bearer " + pmo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "invalid@example.test",
                                "password", "short", "firstName", "New", "lastName", "PM",
                                "role", "PM", "psNumber", "1002"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
        mvc.perform(post("/api/users").header("Authorization", "Bearer " + pmo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "privileged@example.test",
                                "password", "TestPassword!123", "firstName", "New", "lastName", "Admin",
                                "role", "SUPER_ADMIN"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/users").header("Authorization", "Bearer " + pmo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2));
        mvc.perform(get("/api/users?offset=2147483647&limit=200").header("Authorization", "Bearer " + pmo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/api/users?limit=201").header("Authorization", "Bearer " + pmo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.timestamp").isNotEmpty());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
