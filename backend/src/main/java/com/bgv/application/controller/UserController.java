package com.bgv.application.controller;

import com.bgv.application.domain.entity.User;
import com.bgv.application.domain.enums.UserRole;
import com.bgv.application.domain.repository.UserRepository;
import com.bgv.application.dto.auth.UserCreateRequest;
import com.bgv.application.security.SecurityUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody UserCreateRequest request,
                                    @AuthenticationPrincipal SecurityUser actor) {
        if (actor == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthorized");
        }

        // Enforce provisioning authority and tenant scope on the server, not just in the UI.
        UserRole actorRole = activeRole(actor.getRole());
        if (actorRole != UserRole.PMO_ADMIN && actorRole != UserRole.SUPER_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Forbidden");
        }
        if (actor.getOrganizationId() == null || actor.getOrganizationId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account has no organization");
        }

        UserRole requestedRole = activeRole(request.getRole());
        if (requestedRole == null) {
            return invalidField("role", "Role is required");
        }
        if (actorRole == UserRole.PMO_ADMIN && requestedRole != UserRole.PM) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "PMO Admin can provision PM accounts only");
        }
        if (requestedRole != UserRole.PM && requestedRole != UserRole.PMO_ADMIN && requestedRole != UserRole.SUPER_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid provisioning role");
        }

        // BCrypt's password limit is measured in bytes, not Java characters.
        byte[] passwordBytes = request.getPassword().getBytes(StandardCharsets.UTF_8);
        if (passwordBytes.length < 12 || passwordBytes.length > 72) {
            return invalidField("password", "Password must be 12 to 72 UTF-8 bytes");
        }
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        String ps = null;
        if (requestedRole == UserRole.PM) {
            ps = request.getPsNumber() == null ? "" : request.getPsNumber().trim();
            if (!ps.matches("[0-9]+")) {
                return invalidField("psNumber", "PS number must be numeric");
            }
            if (userRepository.existsByPsNumber(ps)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "PS number already exists");
            }
        } else if (request.getPsNumber() != null && !request.getPsNumber().isBlank()) {
            return invalidField("psNumber", "Admin roles cannot have a PS number");
        }
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .role(requestedRole)
                // New accounts inherit the administrator's organization, never one from the request.
                .organizationId(actor.getOrganizationId())
                .psNumber(ps)
                .enabled(true)
                .build();
        userRepository.save(user);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("success", true, "data", publicUser(user)));
    }

    @GetMapping
    public ResponseEntity<?> list(@AuthenticationPrincipal SecurityUser actor,
                                  @RequestParam(defaultValue = "0") int offset,
                                  @RequestParam(defaultValue = "50") int limit) {
        if (actor == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthorized");
        }
        UserRole role = activeRole(actor.getRole());
        if (role != UserRole.PMO_ADMIN && role != UserRole.SUPER_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Forbidden");
        }
        if (role == UserRole.PMO_ADMIN && (actor.getOrganizationId() == null || actor.getOrganizationId().isBlank())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account has no organization");
        }
        if (offset < 0 || limit < 1 || limit > 200) {
            throw new IllegalArgumentException("Invalid offset or limit");
        }
        // Scope the list before calculating the page and its total.
        List<User> users = role == UserRole.SUPER_ADMIN
                ? userRepository.findAll()
                : userRepository.findByOrganizationId(actor.getOrganizationId());
        int end = (int) Math.min((long) offset + limit, users.size());
        List<Map<String, Object>> data = offset >= users.size()
                ? List.of()
                : users.subList(offset, end).stream().map(this::publicUser).toList();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", data,
                "total", users.size(),
                "offset", offset,
                "limit", limit));
    }

    private ResponseEntity<Map<String, Object>> invalidField(String field, String message) {
        return ResponseEntity.badRequest().body(Map.of(
                "success", false, "message", "Validation failed",
                "errors", Map.of(field, message), "timestamp", Instant.now().toString()));
    }

    private UserRole activeRole(UserRole role) {
        if (role == null) return null;
        // Keep legacy account roles aligned with current authorization rules.
        return switch (role) {
            case SYSTEM_ADMIN -> UserRole.SUPER_ADMIN;
            case CLIENT_USER -> UserRole.PM;
            default -> role;
        };
    }

    private Map<String, Object> publicUser(User user) {
        // Return account details without exposing the stored password hash.
        return Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "fullName", user.getFullName(),
                "role", activeRole(user.getRole()).name(),
                "organizationId", user.getOrganizationId() == null ? "" : user.getOrganizationId(),
                "candidateId", user.getCandidateId() == null ? "" : user.getCandidateId(),
                "psNumber", user.getPsNumber() == null ? "" : user.getPsNumber(),
                "enabled", user.isEnabled());
    }
}
