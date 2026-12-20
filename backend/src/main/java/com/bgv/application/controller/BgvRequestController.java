package com.bgv.application.controller;

import com.bgv.application.domain.enums.UserRole;
import com.bgv.application.dto.BgvRequestDTO;
import com.bgv.application.dto.BulkStatusRequest;
import com.bgv.application.entity.BgvRequest;
import com.bgv.application.entity.BgvRequestHistory;
import com.bgv.application.repository.BgvRequestHistoryRepository;
import com.bgv.application.security.SecurityUser;
import com.bgv.application.service.BgvRequestService;
import com.bgv.application.service.ConfigurationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/bgv-requests")
@RequiredArgsConstructor
public class BgvRequestController {
    private final BgvRequestService requests;
    private final BgvRequestHistoryRepository history;
    private final ConfigurationService configuration;

    // The service checks the PM's identity and saves the request and its history together.
    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody BgvRequestDTO dto,
                                    @AuthenticationPrincipal SecurityUser actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("success", true, "data", requests.createRequest(dto, actor)));
    }

    // Only administrators can update; inaccessible requests are reported as not found.
    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable String id, @Valid @RequestBody BgvRequestDTO dto,
                                      @AuthenticationPrincipal SecurityUser actor) {
        BgvRequest result = requests.updateRequest(id, dto, actor);
        if (result == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "BGV request not found");
        return Map.of("success", true, "data", result);
    }

    // A missing or inaccessible request gets the same 404 response.
    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable String id, @AuthenticationPrincipal SecurityUser actor) {
        BgvRequest result = requests.getRequest(id, actor);
        if (result == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "BGV request not found");
        return Map.of("success", true, "data", result);
    }

    // The service scopes records to the account before this controller paginates them in memory.
    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal SecurityUser actor,
                                    @RequestParam(defaultValue = "0") int offset,
                                    @RequestParam(defaultValue = "50") int limit) {
        return page(requests.getAllRequests(actor), offset, limit);
    }

    // PMs can request only their own PS number; PMO admins are limited to their organization.
    @GetMapping("/ps/{psNumber}")
    public Map<String, Object> byPs(@PathVariable String psNumber, @AuthenticationPrincipal SecurityUser actor,
                                    @RequestParam(defaultValue = "0") int offset,
                                    @RequestParam(defaultValue = "50") int limit) {
        return page(requests.getRequestsByPsNumber(psNumber, actor), offset, limit);
    }

    // The service authorizes the entire batch and records its changes in one transaction.
    @PostMapping("/bulk-status")
    public Map<String, Object> bulk(@Valid @RequestBody BulkStatusRequest dto,
                                    @AuthenticationPrincipal SecurityUser actor) {
        return Map.of("success", true, "data", requests.bulkUpdateStatus(dto, actor));
    }

    // Reject a PM's request for another PS number before filtering the history by organization.
    @GetMapping("/history/ps/{psNumber}")
    public Map<String, Object> historyPs(@PathVariable String psNumber, @AuthenticationPrincipal SecurityUser actor,
                                        @RequestParam(defaultValue = "0") int offset,
                                        @RequestParam(defaultValue = "50") int limit) {
        if ((actor.getRole() == UserRole.PM || actor.getRole() == UserRole.CLIENT_USER)
                && !psNumber.equals(actor.getPsNumber())) {
            throw new AccessDeniedException("Cannot access another PS number");
        }
        return page(scoped(history.findByPsNumberOrderBySnapshotAtDesc(psNumber), actor), offset, limit);
    }

    // Resource-PS history is ordered by snapshot time, then restricted to the caller's scope.
    @GetMapping("/history/resource-ps/{resourcePsNo}")
    public Map<String, Object> historyResource(@PathVariable String resourcePsNo, @AuthenticationPrincipal SecurityUser actor,
                                               @RequestParam(defaultValue = "0") int offset,
                                               @RequestParam(defaultValue = "50") int limit) {
        return page(scoped(history.findByResourcePsNoOrderBySnapshotAtDesc(resourcePsNo), actor), offset, limit);
    }

    // Candidate history is ordered by snapshot time, then restricted to the caller's scope.
    @GetMapping("/history/candidate/{candidateId}")
    public Map<String, Object> historyCandidate(@PathVariable String candidateId, @AuthenticationPrincipal SecurityUser actor,
                                                @RequestParam(defaultValue = "0") int offset,
                                                @RequestParam(defaultValue = "50") int limit) {
        return page(scoped(history.findByCandidateIdOrderBySnapshotAtDesc(candidateId), actor), offset, limit);
    }

    // The repository searches PS number, resource name, candidate ID, and status.
    @GetMapping("/history/search/{term}")
    public Map<String, Object> historySearch(@PathVariable String term, @AuthenticationPrincipal SecurityUser actor,
                                             @RequestParam(defaultValue = "0") int offset,
                                             @RequestParam(defaultValue = "50") int limit) {
        return page(scoped(history.searchHistory(term), actor), offset, limit);
    }

    // The frontend uses this configured mapping to select a geo-region for a country.
    @GetMapping("/config/country-georegion-mapping")
    public Map<String, Object> mapping() {
        return Map.of("success", true, "data", configuration.getCountryToGeoRegionMapping());
    }

    private List<BgvRequestHistory> scoped(List<BgvRequestHistory> entries, SecurityUser actor) {
        // Filter history by the authenticated account before calculating page totals.
        UserRole role = switch (actor.getRole()) {
            case SYSTEM_ADMIN -> UserRole.SUPER_ADMIN;
            case CLIENT_USER -> UserRole.PM;
            default -> actor.getRole();
        };
        if (role == UserRole.SUPER_ADMIN) return entries;
        if (role != UserRole.PM && role != UserRole.PMO_ADMIN) throw new AccessDeniedException("Unsupported role");
        if (actor.getOrganizationId() == null) throw new AccessDeniedException("Account has no organization");
        return entries.stream().filter(entry -> actor.getOrganizationId().equals(entry.getOrganizationId())
                && (role == UserRole.PMO_ADMIN || actor.getPsNumber() != null
                && actor.getPsNumber().equals(entry.getPsNumber()))).toList();
    }

    // The total describes all scoped entries; an offset past the end returns an empty page.
    private <T> Map<String, Object> page(List<T> entries, int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 200) throw new IllegalArgumentException("Invalid offset or limit");
        int end = (int) Math.min((long) offset + limit, entries.size());
        return Map.of("success", true, "data", offset >= entries.size() ? List.of() : entries.subList(offset, end),
                "total", entries.size(), "offset", offset, "limit", limit);
    }
}
