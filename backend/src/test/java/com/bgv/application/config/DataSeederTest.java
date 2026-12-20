package com.bgv.application.config;

import com.bgv.application.domain.repository.OrganizationRepository;
import com.bgv.application.domain.repository.UserRepository;
import com.bgv.application.domain.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class DataSeederTest {
    private final UserRepository users = mock(UserRepository.class);
    private final OrganizationRepository organizations = mock(OrganizationRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);

    private DataSeeder seeder() {
        DataSeeder seeder = new DataSeeder(users, organizations, passwords);
        ReflectionTestUtils.setField(seeder, "bootstrapEmail", "");
        ReflectionTestUtils.setField(seeder, "bootstrapPassword", "");
        return seeder;
    }

    @Test
    void postgresRequiresBootstrapCredentialsWithoutAHostedProfile() {
        DataSeeder seeder = seeder();
        assertThrows(IllegalStateException.class, () -> seeder.run());
        verify(organizations, never()).save(any());
    }

    @Test
    void postgresCreatesBootstrapAdminWhenCredentialsAreProvided() {
        DataSeeder seeder = seeder();
        ReflectionTestUtils.setField(seeder, "bootstrapEmail", "admin@example.test");
        ReflectionTestUtils.setField(seeder, "bootstrapPassword", "TestPassword!123");
        seeder.run();
        verify(users).save(argThat(user -> user.getRole() == UserRole.SUPER_ADMIN
                && user.getEmail().equals("admin@example.test")));
        verify(users, never()).saveAll(anyList());
    }

    @Test
    void existingAccountsAreNotReseeded() {
        when(users.count()).thenReturn(1L);
        seeder().run();
        verify(organizations, never()).save(any());
        verify(users, never()).save(any());
        verify(users, never()).saveAll(anyList());
    }

    @Test
    void incompleteBootstrapCredentialsAreRejected() {
        DataSeeder seeder = seeder();
        ReflectionTestUtils.setField(seeder, "bootstrapEmail", "admin@example.test");
        assertThrows(IllegalStateException.class, () -> seeder.run());
        verify(organizations, never()).save(any());
    }
}
