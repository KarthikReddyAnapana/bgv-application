package com.bgv.application.domain.repository;

import com.bgv.application.domain.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByPsNumber(String psNumber);
    java.util.List<User> findByOrganizationId(String organizationId);
}
