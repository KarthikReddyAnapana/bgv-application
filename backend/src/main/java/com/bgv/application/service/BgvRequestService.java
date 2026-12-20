package com.bgv.application.service;

import com.bgv.application.domain.enums.UserRole;
import com.bgv.application.dto.BgvRequestDTO;
import com.bgv.application.dto.BulkStatusRequest;
import com.bgv.application.entity.BgvRequest;
import com.bgv.application.entity.BgvRequestHistory;
import com.bgv.application.repository.BgvRequestHistoryRepository;
import com.bgv.application.repository.BgvRequestRepository;
import com.bgv.application.security.SecurityUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

@Service
public class BgvRequestService {

    @Autowired
    private BgvRequestRepository bgvRequestRepository;

    @Autowired
    private BgvRequestHistoryRepository bgvRequestHistoryRepository;

    @Transactional
    public BgvRequest createRequest(BgvRequestDTO dto, SecurityUser actor) {
        UserRole role = activeRole(actor);
        if (role != UserRole.PM) {
            throw new AccessDeniedException("Only PM accounts can create requests");
        }
        if (actor.getPsNumber() == null || actor.getPsNumber().isBlank()) {
            throw new IllegalArgumentException("PM account has no PS number");
        }
        if (actor.getOrganizationId() == null || !actor.getPsNumber().equals(dto.getPsNumber())) {
            throw new AccessDeniedException("Request does not match the PM account");
        }
        validateIdentifier(dto, null);
        dto.setUserRole(BgvRequest.UserRole.PM);

        if (dto.getCandidateId() != null && !dto.getCandidateId().trim().isEmpty()
                && bgvRequestRepository.existsByCandidateId(dto.getCandidateId())) {
            throw new IllegalArgumentException("Candidate ID already exists: " + dto.getCandidateId());
        }
        if (dto.getResourcePsNo() != null && !dto.getResourcePsNo().trim().isEmpty()
                && bgvRequestRepository.existsByResourcePsNo(dto.getResourcePsNo())) {
            throw new IllegalArgumentException("Resource PS No already exists: " + dto.getResourcePsNo());
        }

        BgvRequest request = new BgvRequest();
        mapDtoToEntity(dto, request);
        request.setOrganizationId(actor.getOrganizationId());
        request.setCreatedByUserId(actor.getId());
        long now = Instant.now().getEpochSecond();
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        BgvRequest saved = bgvRequestRepository.save(request);

        // The snapshot and request share a transaction; neither should persist alone.
        saveHistorySnapshot(saved, "CREATE", actor);
        return saved;
    }

    @Transactional
    public BgvRequest updateRequest(String id, BgvRequestDTO dto, SecurityUser actor) {
        UserRole role = activeRole(actor);
        if (role != UserRole.PMO_ADMIN && role != UserRole.SUPER_ADMIN) {
            throw new AccessDeniedException("PM accounts cannot update requests");
        }
        Optional<BgvRequest> existingRequest = bgvRequestRepository.findById(id);
        if (existingRequest.isPresent()) {
            BgvRequest request = existingRequest.get();
            if (!canAccess(actor, request)) return null;
            validateIdentifier(dto, request);
            // An update must not transfer the request to another PM.
            dto.setPsNumber(request.getPsNumber());
            mapDtoToEntity(dto, request);
            request.setUpdatedAt(Instant.now().getEpochSecond());
            BgvRequest saved = bgvRequestRepository.save(request);
            saveHistorySnapshot(saved, "UPDATE", actor);
            return saved;
        }
        return null;
    }

    private void saveHistorySnapshot(BgvRequest request, String action, SecurityUser actor) {
        // Copy the values at this point in time so later edits do not change past history.
        BgvRequestHistory h = new BgvRequestHistory();
        h.setBgvRequestId(request.getId());
        h.setAction(action);
        h.setPsNumber(request.getPsNumber());
        h.setRequestedByName(request.getRequestedByName());
        h.setRrNumber(request.getRrNumber());
        h.setEmployeeType(request.getEmployeeType());
        h.setCandidateId(request.getCandidateId());
        h.setResourceName(request.getResourceName());
        h.setResourcePsNo(request.getResourcePsNo());
        h.setResourceType(request.getResourceType());
        h.setGeoRegion(request.getGeoRegion());
        h.setCountry(request.getCountry());
        h.setStatus(request.getStatus());
        h.setBgvInitiatedBy(request.getBgvInitiatedBy());
        h.setCommentsFromPmo(request.getCommentsFromPmo());
        h.setBgvStoppedReason(request.getBgvStoppedReason());
        h.setOnboardingType(request.getOnboardingType());
        h.setPriority(request.getPriority());
        h.setRequestSubmittedOn(request.getRequestSubmittedOn());
        h.setUserRole(request.getUserRole());
        h.setCreatedAt(request.getCreatedAt() != null ? request.getCreatedAt() : Instant.now().getEpochSecond());
        h.setSnapshotAt(Instant.now().getEpochSecond());
        h.setOrganizationId(request.getOrganizationId());
        h.setActorUserId(actor == null ? null : actor.getId());
        h.setInterimDate(request.getInterimDate());
        h.setInterimStatus(request.getInterimStatus());
        h.setFinalBgvDate(request.getFinalBgvDate());
        h.setFinalBgvStatus(request.getFinalBgvStatus());
        bgvRequestHistoryRepository.save(h);
    }

    public BgvRequest getRequest(String id, SecurityUser actor) {
        Optional<BgvRequest> request = bgvRequestRepository.findById(id);
        if (request.isPresent() && canAccess(actor, request.get())) return request.get();
        return null;
    }

    public List<BgvRequest> getAllRequests(SecurityUser actor) {
        // PMs see their own requests, PMO admins their organization, and super admins all records.
        UserRole role = activeRole(actor);
        if ((role == UserRole.PM || role == UserRole.PMO_ADMIN)
                && (actor.getOrganizationId() == null || actor.getOrganizationId().isBlank())) {
            throw new AccessDeniedException("Account has no organization");
        }
        if (role == UserRole.PM) {
            return bgvRequestRepository.findByOrganizationIdAndPsNumber(actor.getOrganizationId(), actor.getPsNumber());
        }
        if (role == UserRole.PMO_ADMIN) {
            return bgvRequestRepository.findByOrganizationId(actor.getOrganizationId());
        }
        if (role == UserRole.SUPER_ADMIN) return bgvRequestRepository.findAll();
        throw new AccessDeniedException("Unsupported role");
    }

    public List<BgvRequest> getRequestsByPsNumber(String psNumber, SecurityUser actor) {
        UserRole role = activeRole(actor);
        if ((role == UserRole.PM || role == UserRole.PMO_ADMIN)
                && (actor.getOrganizationId() == null || actor.getOrganizationId().isBlank())) {
            throw new AccessDeniedException("Account has no organization");
        }
        if (role == UserRole.PM) {
            if (actor.getPsNumber() == null || !actor.getPsNumber().equals(psNumber)) {
                throw new AccessDeniedException("Cannot access another PS number");
            }
            return bgvRequestRepository.findByOrganizationIdAndPsNumber(actor.getOrganizationId(), psNumber);
        }
        if (role == UserRole.PMO_ADMIN) {
            return bgvRequestRepository.findByOrganizationIdAndPsNumber(actor.getOrganizationId(), psNumber);
        }
        if (role == UserRole.SUPER_ADMIN) return bgvRequestRepository.findByPsNumber(psNumber);
        throw new AccessDeniedException("Unsupported role");
    }

    @Transactional
    public List<BgvRequest> bulkUpdateStatus(BulkStatusRequest dto, SecurityUser actor) {
        UserRole role = activeRole(actor);
        if (role != UserRole.PMO_ADMIN && role != UserRole.SUPER_ADMIN) {
            throw new AccessDeniedException("PM accounts cannot perform bulk updates");
        }
        LinkedHashSet<String> ids = new LinkedHashSet<>(dto.getRequestIds());
        if (ids.size() != dto.getRequestIds().size() || ids.size() > 200) {
            throw new IllegalArgumentException("Request IDs must be distinct and no more than 200");
        }
        if (dto.getStatus() == null) {
            throw new IllegalArgumentException("Status is required");
        }
        if (dto.getStatus() == BgvRequest.RequestStatus.ON_HOLD
                && (dto.getStoppedReason() == null || dto.getStoppedReason().isBlank())) {
            throw new IllegalArgumentException("Stopped reason is required for ON_HOLD");
        }

        List<BgvRequest> requests = bgvRequestRepository.findAllById(ids);
        if (requests.size() != ids.size()) {
            throw new IllegalArgumentException("One or more request IDs do not exist");
        }
        // Authorize every row before making any change to the batch.
        for (BgvRequest request : requests) {
            if (!canAccess(actor, request)) {
                throw new AccessDeniedException("One or more requests are inaccessible");
            }
        }

        String timestamp = Instant.now().toString();
        String appendedComment = String.format("[%s] %s", timestamp, dto.getComment().trim());
        for (BgvRequest request : requests) {
            String existing = request.getCommentsFromPmo();
            request.setCommentsFromPmo(existing == null || existing.isBlank()
                    ? appendedComment
                    : existing + "\n" + appendedComment);
            request.setStatus(dto.getStatus().name());
            request.setBgvStoppedReason(dto.getStatus() == BgvRequest.RequestStatus.ON_HOLD
                    ? dto.getStoppedReason().trim()
                    : null);
            request.setUpdatedAt(Instant.now().getEpochSecond());
            BgvRequest saved = bgvRequestRepository.save(request);
            saveHistorySnapshot(saved, "BULK_STATUS", actor);
        }
        return requests;
    }

    private UserRole activeRole(SecurityUser actor) {
        if (actor == null || actor.getRole() == null) return null;
        // Map accounts created by older versions to their current permissions.
        return switch (actor.getRole()) {
            case SYSTEM_ADMIN -> UserRole.SUPER_ADMIN;
            case CLIENT_USER -> UserRole.PM;
            default -> actor.getRole();
        };
    }

    private boolean canAccess(SecurityUser actor, BgvRequest request) {
        // PMs need both a matching PS number and organization; PMO admins need the organization.
        UserRole role = activeRole(actor);
        if (role == UserRole.SUPER_ADMIN) return true;
        if (role == UserRole.PMO_ADMIN) {
            return actor.getOrganizationId() != null
                    && actor.getOrganizationId().equals(request.getOrganizationId());
        }
        if (role == UserRole.PM) {
            return actor.getPsNumber() != null
                    && actor.getPsNumber().equals(request.getPsNumber())
                    && actor.getOrganizationId() != null
                    && actor.getOrganizationId().equals(request.getOrganizationId());
        }
        return false;
    }

    private void validateIdentifier(BgvRequestDTO dto, BgvRequest existing) {
        boolean candidate = dto.getEmployeeType() == BgvRequest.EmployeeType.YET_TO_JOIN;
        String identifier = candidate ? dto.getCandidateId() : dto.getResourcePsNo();
        if (identifier != null && !identifier.isBlank()) return;

        // Existing incomplete records remain editable, but valid identifiers cannot be removed.
        if (existing != null && dto.getEmployeeType().name().equals(existing.getEmployeeType())) {
            String previous = candidate ? existing.getCandidateId() : existing.getResourcePsNo();
            if (previous == null || previous.isBlank()) return;
        }
        throw new IllegalArgumentException(candidate
                ? "Candidate ID is required for YET_TO_JOIN"
                : "Resource PS number is required for LTIM_ASSOCIATES");
    }

    private void mapDtoToEntity(BgvRequestDTO dto, BgvRequest request) {
        request.setPsNumber(dto.getPsNumber());
        request.setRequestedByName(dto.getRequestedByName());
        request.setRrNumber(dto.getRrNumber());
        request.setEmployeeType(dto.getEmployeeType() != null ? dto.getEmployeeType().name() : null);
        request.setCandidateId(blankToNull(dto.getCandidateId()));
        request.setResourceName(dto.getResourceName());
        request.setResourcePsNo(blankToNull(dto.getResourcePsNo()));
        request.setResourceType(dto.getResourceType() != null ? dto.getResourceType().name() : null);
        request.setGeoRegion(dto.getGeoRegion() != null ? dto.getGeoRegion().name() : null);
        request.setCountry(dto.getCountry() != null ? dto.getCountry().name() : null);
        request.setStatus(dto.getStatus() != null ? dto.getStatus().name() : null);
        request.setBgvInitiatedBy(dto.getBgvInitiatedBy());
        if (dto.getCommentsFromPmo() != null) {
            request.setCommentsFromPmo(dto.getCommentsFromPmo().trim());
        }

        if (dto.getBgvStoppedReason() != null) {
            request.setBgvStoppedReason(dto.getBgvStoppedReason().trim());
        }
        request.setOnboardingType(dto.getOnboardingType() != null ? dto.getOnboardingType().name() : null);
        request.setPriority(dto.getPriority() != null ? dto.getPriority().name() : "NORMAL");
        request.setRequestSubmittedOn(dto.getRequestSubmittedOn() != null ? dto.getRequestSubmittedOn().toString() : null);
        request.setUserRole(dto.getUserRole() != null ? dto.getUserRole().name() : null);

        request.setInterimDate(dto.getInterimDate() != null && !dto.getInterimDate().trim().isEmpty() ? dto.getInterimDate().trim() : null);
        request.setInterimStatus(dto.getInterimStatus() != null && !dto.getInterimStatus().trim().isEmpty() ? dto.getInterimStatus().trim() : null);
        request.setFinalBgvDate(dto.getFinalBgvDate() != null && !dto.getFinalBgvDate().trim().isEmpty() ? dto.getFinalBgvDate().trim() : null);
        request.setFinalBgvStatus(dto.getFinalBgvStatus() != null && !dto.getFinalBgvStatus().trim().isEmpty() ? dto.getFinalBgvStatus().trim() : null);
    }

    private String blankToNull(String value) {
        // Unique indexes allow multiple NULL values but would treat empty strings as duplicates.
        return value == null || value.isBlank() ? null : value.trim();
    }

}
