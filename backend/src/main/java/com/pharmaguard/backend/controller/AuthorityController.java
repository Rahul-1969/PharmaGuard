package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
import com.pharmaguard.backend.service.PackageAuthorizationService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.GatewayException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

    private final ConsumerReportRepository consumerReportRepository;
    private final PackageAuthorizationService packageAuthorizationService;
    private final PharmaGuardChaincodeService chaincodeService;

    @Autowired
    public AuthorityController(
            ConsumerReportRepository consumerReportRepository,
            PackageAuthorizationService packageAuthorizationService,
            PharmaGuardChaincodeService chaincodeService
    ) {
        this.consumerReportRepository = consumerReportRepository;
        this.packageAuthorizationService = packageAuthorizationService;
        this.chaincodeService = chaincodeService;
    }

    @GetMapping("/reports")
    @PreAuthorize("hasRole('AUTHORITY')")
    public ResponseEntity<List<ReportResponse>> getEscalatedReports() {
        List<ReportResponse> reports = consumerReportRepository.findByStatus(ReportStatus.ESCALATED_TO_AUTHORITY)
                .stream()
                .map(ReportResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(reports);
    }

    @PatchMapping("/reports/{id}/notes")
    @PreAuthorize("hasRole('AUTHORITY')")
    public ResponseEntity<ReportResponse> updateReviewNotes(@PathVariable Long id, @RequestBody Map<String, String> body) {
        ConsumerReport report = consumerReportRepository.findById(id).orElse(null);
        if (report == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        
        if (report.getStatus() != ReportStatus.ESCALATED_TO_AUTHORITY) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        
        String reviewNotes = body.get("reviewNotes");
        report.setReviewNotes(reviewNotes);
        report.setReviewedBy(resolveCurrentUserId());
        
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
        return ResponseEntity.ok(result);
    }
    
    private static Long resolveCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        return null;
    }
}
