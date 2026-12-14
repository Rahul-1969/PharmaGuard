package com.pharmaguard.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmaguard.backend.service.PackageAuthorizationService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import com.pharmaguard.backend.dto.CreatePackageRequest;
import com.pharmaguard.backend.model.ManufacturerPackage;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.repository.ManufacturerPackageRepository;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.GatewayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;

@RestController
@RequestMapping("/api/chaincode")
/*
 * NOTE: The role mapping below is a proof-of-mechanism for RBAC enforcement.
 * Final, spec-accurate authorization rules will be implemented per-feature in Phase H.
 */
public class ChaincodeTestController {

    private static final Logger logger = LoggerFactory.getLogger(ChaincodeTestController.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final Set<String> VALID_PACKAGE_STATES = Set.of(
        "REGISTERED",
        "MANUFACTURED",
        "DISPATCHED",
        "RECEIVED",
        "AVAILABLE",
        "SOLD",
        "RETURNED",
        "RECALLED",
        "EXPIRED",
        "BLOCKED"
    );

    private final PharmaGuardChaincodeService chaincodeService;
    private final PackageAuthorizationService packageAuthorizationService;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final ManufacturerPackageRepository manufacturerPackageRepository;

    @Autowired
    public ChaincodeTestController(
            PharmaGuardChaincodeService chaincodeService,
            PackageAuthorizationService packageAuthorizationService,
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            ManufacturerPackageRepository manufacturerPackageRepository
    ) {
        this.chaincodeService = chaincodeService;
        this.packageAuthorizationService = packageAuthorizationService;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.manufacturerPackageRepository = manufacturerPackageRepository;
    }

    @PostMapping(value = "/test-create", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('MANUFACTURER')")
    public ResponseEntity<String> testCreatePackage(@RequestBody(required = false) CreatePackageRequest request) throws GatewayException, CommitException {
        if (request == null) {
            throw new IllegalArgumentException("Create package request body is required");
        }
        String packageId = requireNonBlank(request.getPackageId(), "packageId");
        String productId = requireNonBlank(request.getProductId(), "productId");
        String batchId = requireNonBlank(request.getBatchId(), "batchId");
        String manufacturer = requireNonBlank(request.getManufacturer(), "manufacturer");
        String manufacturingDateStr = requireNonBlank(request.getManufacturingDate(), "manufacturingDate");
        String expiryDateStr = requireNonBlank(request.getExpiryDate(), "expiryDate");

        LocalDate manufacturingDate = parseIsoDate(manufacturingDateStr, "manufacturingDate");
        LocalDate expiryDate = parseIsoDate(expiryDateStr, "expiryDate");
        if (expiryDate.isBefore(manufacturingDate)) {
            throw new IllegalArgumentException("expiryDate cannot be before manufacturingDate");
        }

        Organization org = packageAuthorizationService.authorizeCreate(manufacturer);

        String result = chaincodeService.createPackage(
                packageId,
                productId,
                batchId,
                org.getOrgName(),
                manufacturingDateStr,
                expiryDateStr
        );

        ManufacturerPackage mp = new ManufacturerPackage();
        mp.setPackageId(packageId);
        mp.setProductId(productId);
        mp.setBatchId(batchId);
        mp.setOrganization(org);
        mp.setLastKnownState("REGISTERED");
        try {
            manufacturerPackageRepository.save(mp);
        } catch (RuntimeException dbEx) {
            String txId = extractTransactionIdQuietly(result);
            logger.error(
                    "Fabric createPackage committed for packageId={} (txId={}), but off-chain manufacturer_packages index persistence failed for orgId={}",
                    packageId,
                    txId,
                    org.getId(),
                    dbEx
            );
            throw new IllegalStateException(
                    "Package " + packageId + " was committed to the Fabric ledger (txId=" + txId
                            + "), but saving the PostgreSQL dashboard index failed; manual reconciliation is required",
                    dbEx
            );
        }

        return ResponseEntity.ok(result);
    }

    @PostMapping(value = "/test-transfer/{packageId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY')")
    public ResponseEntity<String> testTransferPackage(@PathVariable String packageId, @RequestBody(required = false) com.pharmaguard.backend.dto.TransferPackageRequest request) throws GatewayException, CommitException {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        if (request == null) {
            throw new IllegalArgumentException("Transfer request body is required");
        }
        if (request.getPackageId() != null && !request.getPackageId().trim().isEmpty()
                && !request.getPackageId().trim().equals(cleanPackageId)) {
            throw new IllegalArgumentException("Request body packageId does not match path packageId");
        }
        String currentOwner = requireNonBlank(request.getCurrentOwner(), "currentOwner");
        String newOwner = requireNonBlank(request.getNewOwner(), "newOwner");
        if (currentOwner.equals(newOwner)) {
            throw new IllegalArgumentException("newOwner must be different from currentOwner");
        }

        PackageAuthorizationService.AuthorizedTransfer authorized =
                packageAuthorizationService.authorizeTransfer(cleanPackageId, currentOwner, newOwner);

        String result = chaincodeService.transferPackage(
                cleanPackageId,
                authorized.ledgerOwner(),
                authorized.canonicalNewOwner()
        );
        return ResponseEntity.ok(result);
    }

    @PostMapping(value = "/test-update/{packageId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'ADMIN')")
    public ResponseEntity<String> testUpdatePackageState(@PathVariable String packageId, @RequestParam String newState) throws GatewayException, CommitException {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String cleanNewState = requireNonBlank(newState, "newState");
        if (!VALID_PACKAGE_STATES.contains(cleanNewState)) {
            throw new IllegalArgumentException("Invalid package state: " + cleanNewState);
        }

        PackageAuthorizationService.AuthorizedStateUpdate authorized =
                packageAuthorizationService.authorizeStateUpdate(cleanPackageId, cleanNewState);

        String result = chaincodeService.updatePackageState(
                cleanPackageId,
                authorized.ledgerOwner(),
                authorized.ledgerState(),
                cleanNewState
        );
        syncManufacturerPackageStateQuietly(cleanPackageId, cleanNewState);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/test-query/{packageId}")
    @PreAuthorize("hasAnyRole('MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'AUTHORITY', 'ADMIN')")
    public ResponseEntity<String> testQueryPackage(@PathVariable String packageId) throws GatewayException {
        packageAuthorizationService.authorizeQueryAccess();
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String result = chaincodeService.queryPackage(cleanPackageId);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/test-verify/{packageId}")
    @PreAuthorize("hasAnyRole('MANUFACTURER', 'DISTRIBUTOR', 'WHOLESALER', 'PHARMACY', 'AUTHORITY', 'ADMIN')")
    public ResponseEntity<String> testVerifyPackage(
            @PathVariable String packageId,
            @RequestParam(required = false, defaultValue = "") String verifyingParty) throws GatewayException {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String trustedVerifyingParty = packageAuthorizationService.authorizeVerifyAccess(verifyingParty);
        String result = chaincodeService.verifyPackage(cleanPackageId, trustedVerifyingParty);
        return ResponseEntity.ok(result);
    }

    private void syncManufacturerPackageStateQuietly(String packageId, String newState) {
        try {
            manufacturerPackageRepository.findByPackageId(packageId).ifPresent(mp -> {
                mp.setLastKnownState(newState);
                manufacturerPackageRepository.save(mp);
            });
        } catch (RuntimeException dbEx) {
            logger.warn("Ledger update succeeded for packageId={}, but PostgreSQL lastKnownState cache sync failed", packageId, dbEx);
        }
    }

    private static String extractTransactionIdQuietly(String chaincodeJson) {
        if (chaincodeJson == null || chaincodeJson.isBlank()) {
            return "unknown";
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(chaincodeJson);
            String txId = node.path("transactionId").asText("");
            return txId.isBlank() ? "unknown" : txId;
        } catch (Exception ex) {
            return "unknown";
        }
    }

    private String requireNonBlank(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value.trim();
    }

    private LocalDate parseIsoDate(String value, String fieldName) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(fieldName + " must be a valid ISO-8601 date (yyyy-MM-dd)");
        }
    }
}
