package com.pharmaguard.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmaguard.backend.dto.ManufacturerPackageDetailResponse;
import com.pharmaguard.backend.dto.ManufacturerPackageResponse;
import com.pharmaguard.backend.dto.ManufacturerReportResponse;
import com.pharmaguard.backend.exception.OrganizationNotApprovedException;
import com.pharmaguard.backend.model.ConsumerScanHistory;
import com.pharmaguard.backend.model.ManufacturerPackage;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
import com.pharmaguard.backend.repository.ConsumerScanHistoryRepository;
import com.pharmaguard.backend.repository.ManufacturerPackageRepository;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/manufacturer")
public class ManufacturerDashboardController {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final ManufacturerPackageRepository manufacturerPackageRepository;
    private final PharmaGuardChaincodeService chaincodeService;
    private final ConsumerScanHistoryRepository consumerScanHistoryRepository;
    private final ConsumerReportRepository consumerReportRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ManufacturerDashboardController(UserRepository userRepository, OrganizationRepository organizationRepository, ManufacturerPackageRepository manufacturerPackageRepository, PharmaGuardChaincodeService chaincodeService, ConsumerScanHistoryRepository consumerScanHistoryRepository, ConsumerReportRepository consumerReportRepository) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.manufacturerPackageRepository = manufacturerPackageRepository;
        this.chaincodeService = chaincodeService;
        this.consumerScanHistoryRepository = consumerScanHistoryRepository;
        this.consumerReportRepository = consumerReportRepository;
    }

    private Organization resolveApprovedManufacturerOrganization() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new OrganizationNotApprovedException("Authenticated user not found"));
        if (!user.isEnabled() || user.getRole() != Role.MANUFACTURER) {
            throw new OrganizationNotApprovedException("Active MANUFACTURER account required");
        }
        Organization org = organizationRepository.findByOwningUser(user)
                .orElseThrow(() -> new OrganizationNotApprovedException("No organization registered for this user"));
        if (org.getApprovalStatus() != OrganizationStatus.APPROVED || org.getOrgType() != OrganizationType.MANUFACTURER) {
            throw new OrganizationNotApprovedException(
                "Manufacturer dashboard requires an APPROVED MANUFACTURER organization (status: " + org.getApprovalStatus() + ")");
        }
        return org;
    }

    @GetMapping("/organization")
    @PreAuthorize("hasRole('MANUFACTURER')")
    public ResponseEntity<Map<String, String>> getOrganization() {
        Organization org = resolveApprovedManufacturerOrganization();
        return ResponseEntity.ok(Map.of("orgName", org.getOrgName()));
    }

    @GetMapping("/packages")
    @PreAuthorize("hasRole('MANUFACTURER')")
    public ResponseEntity<List<ManufacturerPackageResponse>> listPackages() {
        Organization org = resolveApprovedManufacturerOrganization();
        List<ManufacturerPackageResponse> packages = manufacturerPackageRepository.findByOrganization(org)
                .stream()
                .map(ManufacturerPackageResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(packages);
    }

    @GetMapping("/packages/{packageId}")
    @PreAuthorize("hasRole('MANUFACTURER')")
    public ResponseEntity<ManufacturerPackageDetailResponse> getPackageDetail(@PathVariable String packageId) {
        Organization org = resolveApprovedManufacturerOrganization();
        Optional<ManufacturerPackage> pkgOpt = manufacturerPackageRepository.findByPackageId(packageId);
        
        if (pkgOpt.isEmpty() || !pkgOpt.get().getOrganization().getId().equals(org.getId())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        
        ManufacturerPackage pkg = pkgOpt.get();
        ManufacturerPackageDetailResponse detail = new ManufacturerPackageDetailResponse();
        detail.setPackageId(pkg.getPackageId());
        detail.setProductId(pkg.getProductId());
        detail.setBatchId(pkg.getBatchId());
        detail.setLastKnownState(pkg.getLastKnownState());
        detail.setCreatedAt(pkg.getCreatedAt());
        
        try {
            String packageData = chaincodeService.queryPackage(packageId);
            JsonNode packageNode = objectMapper.readTree(packageData);
            detail.setCurrentState(packageNode.path("currentState").asText());
            detail.setCurrentOwner(packageNode.path("currentOwner").asText());
        } catch (Exception e) {
            // Best effort
        }
        
        List<ConsumerScanHistory> historyList = consumerScanHistoryRepository.findByPackageIdOrderByScannedAtDesc(packageId);
        for (ConsumerScanHistory history : historyList) {
            if (history.getAnomalyFlag() != null && !history.getAnomalyFlag().equals("NONE")) {
                detail.setAnomalyFlag(history.getAnomalyFlag());
                detail.setAnomalyReason(history.getAnomalyReason());
                break; // Take the most recent one with an anomaly
            }
        }
        
        return ResponseEntity.ok(detail);
    }

    @GetMapping("/reports")
    @PreAuthorize("hasRole('MANUFACTURER')")
    public ResponseEntity<List<ManufacturerReportResponse>> listReports() {
        Organization org = resolveApprovedManufacturerOrganization();
        List<String> packageIds = manufacturerPackageRepository.findByOrganization(org)
                .stream()
                .map(ManufacturerPackage::getPackageId)
                .collect(Collectors.toList());
                
        if (packageIds.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
                
        List<ManufacturerReportResponse> reports = consumerReportRepository.findByPackageIdIn(packageIds)
                .stream()
                .map(ManufacturerReportResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(reports);
    }
}
