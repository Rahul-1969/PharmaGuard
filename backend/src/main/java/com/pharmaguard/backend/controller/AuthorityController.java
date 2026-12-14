package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
import com.pharmaguard.backend.repository.ManufacturerPackageRepository;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.PackageAuthorizationService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.GatewayException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/authority")
public class AuthorityController {

    private static final int MAX_REVIEW_NOTES_LENGTH = 2000;

    private final ConsumerReportRepository consumerReportRepository;
    private final PackageAuthorizationService packageAuthorizationService;
    private final PharmaGuardChaincodeService chaincodeService;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final ManufacturerPackageRepository manufacturerPackageRepository;

    public AuthorityController(
            ConsumerReportRepository consumerReportRepository,
            PackageAuthorizationService packageAuthorizationService,
            PharmaGuardChaincodeService chaincodeService
    ) {
        this(consumerReportRepository, packageAuthorizationService, chaincodeService, null, null, null);
    }

    @Autowired
    public AuthorityController(
            ConsumerReportRepository consumerReportRepository,
            PackageAuthorizationService packageAuthorizationService,
            PharmaGuardChaincodeService chaincodeService,
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            ManufacturerPackageRepository manufacturerPackageRepository
    ) {
        this.consumerReportRepository = consumerReportRepository;
        this.packageAuthorizationService = packageAuthorizationService;
        this.chaincodeService = chaincodeService;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.manufacturerPackageRepository = manufacturerPackageRepository;
    }

    @GetMapping("/reports")
    @PreAuthorize("hasRole('AUTHORITY')")
    public ResponseEntity<List<ReportResponse>> getEscalatedReports() {
        requireEnabledAuthorityUser();
        List<ReportResponse> reports = consumerReportRepository.findByStatus(ReportStatus.ESCALATED_TO_AUTHORITY)
                .stream()
                .map(ReportResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(reports);
    }

    @PatchMapping("/reports/{id}/notes")
    @PreAuthorize("hasRole('AUTHORITY')")
    public ResponseEntity<ReportResponse> updateReviewNotes(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        User authorityUser = requireEnabledAuthorityUser();
        if (body == null || !body.containsKey("reviewNotes") || body.get("reviewNotes") == null) {
            throw new IllegalArgumentException("reviewNotes field is required");
        }
        String reviewNotes = body.get("reviewNotes").trim();
        if (reviewNotes.length() > MAX_REVIEW_NOTES_LENGTH) {
            throw new IllegalArgumentException("reviewNotes must not exceed " + MAX_REVIEW_NOTES_LENGTH + " characters");
        }

        ConsumerReport report = consumerReportRepository.findById(id).orElse(null);
        if (report == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        if (report.getStatus() != ReportStatus.ESCALATED_TO_AUTHORITY) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        report.setReviewNotes(reviewNotes);
        report.setReviewedBy(authorityUser != null ? authorityUser.getId() : null);

        consumerReportRepository.save(report);

        return ResponseEntity.ok(ReportResponse.from(report));
    }

    @PostMapping(value = "/packages/{packageId}/recall", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('AUTHORITY')")
    public ResponseEntity<String> recallPackage(@PathVariable String packageId) throws GatewayException, CommitException {
        return executeComplianceAction(packageId, "RECALLED");
    }

    @PostMapping(value = "/packages/{packageId}/block", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('AUTHORITY')")
    public ResponseEntity<String> blockPackage(@PathVariable String packageId) throws GatewayException, CommitException {
        return executeComplianceAction(packageId, "BLOCKED");
    }

    private ResponseEntity<String> executeComplianceAction(String packageId, String targetState) throws GatewayException, CommitException {
        if (packageId == null || packageId.trim().isEmpty()) {
            throw new IllegalArgumentException("packageId must not be blank");
        }
        String cleanPackageId = packageId.trim();
        PackageAuthorizationService.AuthorizedStateUpdate authorized =
                packageAuthorizationService.authorizeAuthorityComplianceUpdate(cleanPackageId, targetState);

        String result = chaincodeService.updatePackageState(
                cleanPackageId,
                authorized.ledgerOwner(),
                authorized.ledgerState(),
                targetState
        );
        syncManufacturerPackageStateQuietly(cleanPackageId, targetState);
        return ResponseEntity.ok(result);
    }

    private User requireEnabledAuthorityUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new AccessDeniedException("Authentication is required");
        }
        if (userRepository == null) {
            return null;
        }
        User user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("User account not found"));
        if (!user.isEnabled() || user.getRole() != Role.AUTHORITY) {
            throw new AccessDeniedException("Enabled AUTHORITY user account is required");
        }
        if (organizationRepository != null) {
            organizationRepository.findByOwningUser(user).ifPresent(org -> {
                if (org.getApprovalStatus() != OrganizationStatus.APPROVED) {
                    throw new AccessDeniedException("Authority organization is not approved");
                }
            });
        }
        return user;
    }

    private void syncManufacturerPackageStateQuietly(String packageId, String targetState) {
        if (manufacturerPackageRepository == null) {
            return;
        }
        try {
            manufacturerPackageRepository.findByPackageId(packageId).ifPresent(mp -> {
                mp.setLastKnownState(targetState);
                manufacturerPackageRepository.save(mp);
            });
        } catch (RuntimeException ignored) {
            // Keep committed Fabric compliance action result intact; DB cache sync is best-effort.
        }
    }
}
