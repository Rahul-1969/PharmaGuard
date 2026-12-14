package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.OrganizationResponse;
import com.pharmaguard.backend.dto.OrganizationReviewRequest;
import com.pharmaguard.backend.exception.OrganizationNotFoundException;
import com.pharmaguard.backend.exception.PackageStateConflictException;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/organizations")
@PreAuthorize("hasRole('ADMIN')")
public class OrganizationAdminController {

    private static final Map<OrganizationStatus, Set<OrganizationStatus>> ALLOWED_STATUS_TRANSITIONS = Map.of(
            OrganizationStatus.PENDING_APPROVAL, Set.of(OrganizationStatus.APPROVED, OrganizationStatus.REJECTED),
            OrganizationStatus.APPROVED, Set.of(OrganizationStatus.SUSPENDED),
            OrganizationStatus.SUSPENDED, Set.of(OrganizationStatus.APPROVED, OrganizationStatus.REJECTED),
            OrganizationStatus.REJECTED, Set.of()
    );

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;

    public OrganizationAdminController(OrganizationRepository organizationRepository) {
        this(organizationRepository, null);
    }

    @Autowired
    public OrganizationAdminController(OrganizationRepository organizationRepository, UserRepository userRepository) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrganizationResponse>> listOrganizations(@RequestParam(required = false) OrganizationStatus status) {
        requireEnabledAdminUsername();
        List<Organization> orgs = organizationRepository.findAll();
        if (status != null) {
            orgs = orgs.stream().filter(o -> o.getApprovalStatus() == status).collect(Collectors.toList());
        }
        List<OrganizationResponse> response = orgs.stream()
                .map(OrganizationResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizationResponse> getOrganization(@PathVariable Long id) {
        requireEnabledAdminUsername();
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new OrganizationNotFoundException(id));
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizationResponse> approveOrganization(@PathVariable Long id) {
        String username = requireEnabledAdminUsername();
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new OrganizationNotFoundException(id));

        validateTransition(org.getApprovalStatus(), OrganizationStatus.APPROVED);
        org.setApprovalStatus(OrganizationStatus.APPROVED);
        org.setReviewedBy(username);
        organizationRepository.save(org);
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizationResponse> rejectOrganization(
            @PathVariable Long id,
            @Valid @RequestBody OrganizationReviewRequest request) {
        String username = requireEnabledAdminUsername();
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new OrganizationNotFoundException(id));

        validateTransition(org.getApprovalStatus(), OrganizationStatus.REJECTED);
        org.setApprovalStatus(OrganizationStatus.REJECTED);
        org.setReviewedBy(username);
        org.setReviewNotes(normalizeNotes(request != null ? request.getReviewNotes() : null));
        organizationRepository.save(org);
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizationResponse> suspendOrganization(
            @PathVariable Long id,
            @Valid @RequestBody OrganizationReviewRequest request) {
        String username = requireEnabledAdminUsername();
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new OrganizationNotFoundException(id));

        validateTransition(org.getApprovalStatus(), OrganizationStatus.SUSPENDED);
        org.setApprovalStatus(OrganizationStatus.SUSPENDED);
        org.setReviewedBy(username);
        org.setReviewNotes(normalizeNotes(request != null ? request.getReviewNotes() : null));
        organizationRepository.save(org);
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    private void validateTransition(OrganizationStatus current, OrganizationStatus target) {
        Set<OrganizationStatus> allowed = ALLOWED_STATUS_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(target)) {
            throw new PackageStateConflictException(
                    "Invalid organization status transition from " + current + " to " + target);
        }
    }

    private String normalizeNotes(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("reviewNotes must not exceed 255 characters");
        }
        return trimmed;
    }

    private String requireEnabledAdminUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new AccessDeniedException("Authentication required");
        }
        if (userRepository != null) {
            userRepository.findByUsername(auth.getName()).ifPresent(user -> {
                if (!user.isEnabled()) {
                    throw new AccessDeniedException("User account is disabled");
                }
            });
        }
        return auth.getName();
    }
}
