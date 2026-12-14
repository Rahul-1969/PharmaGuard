package com.pharmaguard.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmaguard.backend.exception.OrganizationNotApprovedException;
import com.pharmaguard.backend.exception.PackageStateConflictException;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import org.hyperledger.fabric.client.GatewayException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Backend compensating authorization layer that verifies authenticated user/organization
 * ownership against authoritative Hyperledger Fabric ledger records.
 *
 * <p>Architectural limitation: FabricGatewayConfig submits all backend transactions under a
 * single shared Org1MSP Admin identity, so chaincode cannot independently identify the
 * application caller via ctx.getClientIdentity(). Per-organization Fabric CA identities and
 * gateway signers remain required for cryptographic on-chain actor enforcement.
 */
@Service
public class PackageAuthorizationService {

    public record AuthorizedTransfer(
            Organization callerOrganization,
            Organization destinationOrganization,
            String ledgerOwner,
            String canonicalNewOwner
    ) {}

    public record AuthorizedStateUpdate(
            String ledgerOwner,
            String ledgerState
    ) {}

    private static final Set<Role> CUSTODIAN_ROLES = Set.of(
            Role.MANUFACTURER,
            Role.DISTRIBUTOR,
            Role.WHOLESALER,
            Role.PHARMACY
    );

    private static final Map<OrganizationType, Integer> SUPPLY_CHAIN_TIER = Map.of(
            OrganizationType.MANUFACTURER, 0,
            OrganizationType.DISTRIBUTOR, 1,
            OrganizationType.WHOLESALER, 2,
            OrganizationType.PHARMACY, 3
    );

    private static final Set<String> TERMINAL_STATES = Set.of("RECALLED", "EXPIRED", "BLOCKED");
    private static final Set<String> EXPIRED_ALLOWED_TARGETS = Set.of("EXPIRED", "RECALLED", "BLOCKED");

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "REGISTERED", Set.of("MANUFACTURED"),
            "MANUFACTURED", Set.of("DISPATCHED"),
            "DISPATCHED", Set.of("RECEIVED"),
            "RECEIVED", Set.of("AVAILABLE"),
            "AVAILABLE", Set.of("SOLD"),
            "SOLD", Set.of("RETURNED"),
            "RETURNED", Set.of("AVAILABLE")
    );

    private static final Set<Role> DISPATCH_ROLES = Set.of(Role.MANUFACTURER, Role.DISTRIBUTOR, Role.WHOLESALER);
    private static final Set<Role> RECEIVE_ROLES = Set.of(Role.DISTRIBUTOR, Role.WHOLESALER, Role.PHARMACY);

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PharmaGuardChaincodeService chaincodeService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PackageAuthorizationService(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            PharmaGuardChaincodeService chaincodeService
    ) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.chaincodeService = chaincodeService;
    }

    /**
     * Authorizes package creation for an approved MANUFACTURER organization without allowing
     * another organization to be claimed as manufacturer.
     */
    public Organization authorizeCreate(String cleanManufacturer) {
        User currentUser = requireAuthenticatedUser();
        if (currentUser.getRole() != Role.MANUFACTURER) {
            throw new AccessDeniedException("Only an approved MANUFACTURER organization can create packages");
        }

        Organization callerOrg = requireApprovedCallerOrganization(currentUser);
        if (callerOrg.getOrgType() != OrganizationType.MANUFACTURER) {
            throw new AccessDeniedException("Authenticated organization is not a MANUFACTURER organization");
        }

        Organization claimedOrg = resolveUniqueApprovedOrganization(cleanManufacturer, "manufacturer");
        if (!callerOrg.getId().equals(claimedOrg.getId())) {
            throw new AccessDeniedException(
                    "Authenticated organization '" + callerOrg.getOrgName()
                            + "' cannot create packages claiming manufacturer '" + cleanManufacturer + "'"
            );
        }

        return callerOrg;
    }

    /**
     * Authorizes custody transfer using the live Fabric ledger record as the owner source of truth.
     */
    public AuthorizedTransfer authorizeTransfer(
            String cleanPackageId,
            String cleanClaimedCurrentOwner,
            String cleanNewOwner
    ) throws GatewayException {
        User currentUser = requireAuthenticatedUser();
        if (!CUSTODIAN_ROLES.contains(currentUser.getRole())) {
            throw new AccessDeniedException("Only an approved supply-chain organization can transfer package custody");
        }

        Organization callerOrg = requireApprovedCallerOrganization(currentUser);
        JsonNode ledgerPackage = fetchLedgerPackage(cleanPackageId);

        String ledgerOwner = requireLedgerText(ledgerPackage, "currentOwner", cleanPackageId);
        String ledgerState = requireLedgerText(ledgerPackage, "currentState", cleanPackageId);
        boolean recallFlag = ledgerPackage.path("recallStatus").asBoolean(false);
        String expiryDateStr = ledgerPackage.path("expiryDate").asText("");

        Organization ledgerOwnerOrg = resolveUniqueApprovedOrganization(ledgerOwner, "ledger currentOwner");
        if (!callerOrg.getId().equals(ledgerOwnerOrg.getId())) {
            throw new AccessDeniedException(
                    "Authenticated organization '" + callerOrg.getOrgName()
                            + "' is not the ledger current owner of package " + cleanPackageId
            );
        }

        if (!cleanClaimedCurrentOwner.equals(ledgerOwner)) {
            throw new PackageStateConflictException(
                    "Client-supplied currentOwner '" + cleanClaimedCurrentOwner
                            + "' does not match authoritative ledger currentOwner"
            );
        }

        Organization destinationOrg = resolveUniqueApprovedOrganization(cleanNewOwner, "destination newOwner");
        if (callerOrg.getId().equals(destinationOrg.getId())) {
            throw new IllegalArgumentException("Destination organization must differ from current owner organization");
        }

        validateTransferableState(cleanPackageId, ledgerState, recallFlag, expiryDateStr);
        validateSupplyChainTransferHop(callerOrg.getOrgType(), destinationOrg.getOrgType(), ledgerState);

        return new AuthorizedTransfer(callerOrg, destinationOrg, ledgerOwner, destinationOrg.getOrgName());
    }

    /**
     * Authorizes a lifecycle state transition against caller identity, organization ownership,
     * ledger state, and role-to-transition policy.
     */
    public AuthorizedStateUpdate authorizeStateUpdate(String cleanPackageId, String cleanNewState) throws GatewayException {
        User currentUser = requireAuthenticatedUser();
        Role role = currentUser.getRole();

        if (!CUSTODIAN_ROLES.contains(role) && role != Role.ADMIN) {
            throw new AccessDeniedException("Role " + role + " is not permitted to update package state");
        }

        Organization callerOrg = CUSTODIAN_ROLES.contains(role) ? requireApprovedCallerOrganization(currentUser) : null;
        JsonNode ledgerPackage = fetchLedgerPackage(cleanPackageId);

        String ledgerOwner = requireLedgerText(ledgerPackage, "currentOwner", cleanPackageId);
        String ledgerState = requireLedgerText(ledgerPackage, "currentState", cleanPackageId);
        boolean recallFlag = ledgerPackage.path("recallStatus").asBoolean(false);
        String expiryDateStr = ledgerPackage.path("expiryDate").asText("");

        if (role == Role.ADMIN) {
            // ADMIN has no supply-chain organization and cannot advance operational lifecycle states.
            // Compliance terminal actions (RECALLED, BLOCKED, EXPIRED) remain allowed on non-terminal packages
            // pending future multi-party/AUTHORITY regulatory governance.
            if (!TERMINAL_STATES.contains(cleanNewState)) {
                throw new AccessDeniedException(
                        "ADMIN cannot perform operational supply-chain state transition to " + cleanNewState
                );
            }
            validateLifecycleTransition(cleanPackageId, ledgerState, recallFlag, expiryDateStr, cleanNewState);
            return new AuthorizedStateUpdate(ledgerOwner, ledgerState);
        }

        Organization ledgerOwnerOrg = resolveUniqueApprovedOrganization(ledgerOwner, "ledger currentOwner");
        if (!callerOrg.getId().equals(ledgerOwnerOrg.getId())) {
            throw new AccessDeniedException(
                    "Authenticated organization '" + callerOrg.getOrgName()
                            + "' is not the ledger current owner of package " + cleanPackageId
            );
        }

        if ("BLOCKED".equals(cleanNewState)) {
            throw new AccessDeniedException("Ordinary supply-chain users cannot set package state to BLOCKED");
        }
        if (("RECALLED".equals(cleanNewState) || "EXPIRED".equals(cleanNewState)) && role != Role.MANUFACTURER) {
            throw new AccessDeniedException(
                    "Role " + role + " cannot transition a package to terminal state " + cleanNewState
            );
        }

        validateLifecycleTransition(cleanPackageId, ledgerState, recallFlag, expiryDateStr, cleanNewState);

        if (!TERMINAL_STATES.contains(cleanNewState)) {
            validateOperationalRoleForTransition(role, ledgerState, cleanNewState);
        }

        return new AuthorizedStateUpdate(ledgerOwner, ledgerState);
    }

    /**
     * Authorizes regulatory recall or block transitions for an authenticated, enabled AUTHORITY
     * user (and if an organization record happens to be linked, requires APPROVED status) without
     * permitting operational supply-chain transitions or bypassing terminal-state protections.
     */
    public AuthorizedStateUpdate authorizeAuthorityComplianceUpdate(String cleanPackageId, String cleanNewState) throws GatewayException {
        User currentUser = requireAuthenticatedUser();
        if (currentUser.getRole() != Role.AUTHORITY) {
            throw new AccessDeniedException("Only an enabled AUTHORITY user can perform regulatory package actions");
        }

        // Admin-provisioned AUTHORITY accounts do not require an Organization record,
        // but reject if a non-approved organization record happens to be linked.
        organizationRepository.findByOwningUser(currentUser).ifPresent(org -> {
            if (org.getApprovalStatus() != OrganizationStatus.APPROVED) {
                throw new OrganizationNotApprovedException(
                        "Authority organization not approved (status: " + org.getApprovalStatus() + ")"
                );
            }
        });

        if (!"RECALLED".equals(cleanNewState) && !"BLOCKED".equals(cleanNewState)) {
            throw new AccessDeniedException(
                    "AUTHORITY compliance action is restricted to RECALLED or BLOCKED, not " + cleanNewState
            );
        }

        JsonNode ledgerPackage = fetchLedgerPackage(cleanPackageId);
        String ledgerOwner = requireLedgerText(ledgerPackage, "currentOwner", cleanPackageId);
        String ledgerState = requireLedgerText(ledgerPackage, "currentState", cleanPackageId);
        boolean recallFlag = ledgerPackage.path("recallStatus").asBoolean(false);
        String expiryDateStr = ledgerPackage.path("expiryDate").asText("");

        validateLifecycleTransition(cleanPackageId, ledgerState, recallFlag, expiryDateStr, cleanNewState);
        return new AuthorizedStateUpdate(ledgerOwner, ledgerState);
    }

    /**
     * Authorizes read-only ledger queries for enabled ADMIN, AUTHORITY (with optional APPROVED org),
     * or supply-chain users whose organization is APPROVED and matches their role.
     */
    public void authorizeQueryAccess() {
        User currentUser = requireAuthenticatedUser();
        Role role = currentUser.getRole();
        if (role == Role.ADMIN) {
            return;
        }
        if (role == Role.AUTHORITY) {
            organizationRepository.findByOwningUser(currentUser).ifPresent(org -> {
                if (org.getApprovalStatus() != OrganizationStatus.APPROVED) {
                    throw new OrganizationNotApprovedException(
                            "Authority organization not approved (status: " + org.getApprovalStatus() + ")"
                    );
                }
            });
            return;
        }
        if (CUSTODIAN_ROLES.contains(role)) {
            requireApprovedCallerOrganization(currentUser);
            return;
        }
        throw new AccessDeniedException("Role " + role + " is not permitted to query supply-chain packages");
    }

    /**
     * Derives the trusted verifyingParty for authenticated verify calls instead of trusting
     * arbitrary client-supplied organization names.
     */
    public String authorizeVerifyAccess(String requestedVerifyingParty) {
        User currentUser = requireAuthenticatedUser();
        Role role = currentUser.getRole();
        if (CUSTODIAN_ROLES.contains(role)) {
            Organization callerOrg = requireApprovedCallerOrganization(currentUser);
            String trimmedRequested = requestedVerifyingParty == null ? "" : requestedVerifyingParty.trim();
            if (!trimmedRequested.isEmpty() && !trimmedRequested.equals(callerOrg.getOrgName())) {
                throw new AccessDeniedException(
                        "Authenticated organization '" + callerOrg.getOrgName()
                                + "' cannot claim verifyingParty '" + trimmedRequested + "'"
                );
            }
            return callerOrg.getOrgName();
        }
        if (role == Role.AUTHORITY) {
            organizationRepository.findByOwningUser(currentUser).ifPresent(org -> {
                if (org.getApprovalStatus() != OrganizationStatus.APPROVED) {
                    throw new OrganizationNotApprovedException(
                            "Authority organization not approved (status: " + org.getApprovalStatus() + ")"
                    );
                }
            });
            String trimmedRequested = requestedVerifyingParty == null ? "" : requestedVerifyingParty.trim();
            return trimmedRequested.isEmpty() ? role.name() : trimmedRequested;
        }
        if (role == Role.ADMIN) {
            String trimmedRequested = requestedVerifyingParty == null ? "" : requestedVerifyingParty.trim();
            return trimmedRequested.isEmpty() ? role.name() : trimmedRequested;
        }
        throw new AccessDeniedException("Role " + role + " is not permitted to run supply-chain verification");
    }

    private void validateOperationalRoleForTransition(Role role, String currentState, String newState) {
        switch (newState) {
            case "MANUFACTURED":
                if (role != Role.MANUFACTURER) {
                    throw new AccessDeniedException("Only the owning MANUFACTURER can mark a package MANUFACTURED");
                }
                break;
            case "DISPATCHED":
                if (!DISPATCH_ROLES.contains(role)) {
                    throw new AccessDeniedException("Role " + role + " cannot mark a package DISPATCHED");
                }
                break;
            case "RECEIVED":
                if (!RECEIVE_ROLES.contains(role)) {
                    throw new AccessDeniedException("Role " + role + " cannot mark a package RECEIVED");
                }
                break;
            case "AVAILABLE":
                if ("RECEIVED".equals(currentState)) {
                    if (role != Role.PHARMACY) {
                        throw new AccessDeniedException("Only the owning PHARMACY can mark RECEIVED stock AVAILABLE");
                    }
                } else if ("RETURNED".equals(currentState)) {
                    // Explicit restrictive policy for ambiguous RETURNED -> AVAILABLE path:
                    // only the current ledger-owning MANUFACTURER may re-release returned stock.
                    if (role != Role.MANUFACTURER) {
                        throw new AccessDeniedException(
                                "RETURNED -> AVAILABLE transition is restricted to the current owning MANUFACTURER"
                        );
                    }
                }
                break;
            case "SOLD":
            case "RETURNED":
                if (role != Role.PHARMACY) {
                    throw new AccessDeniedException("Only the owning PHARMACY can mark a package " + newState);
                }
                break;
            default:
                throw new AccessDeniedException("Unsupported operational transition to " + newState);
        }
    }

    private void validateTransferableState(
            String packageId,
            String currentState,
            boolean recallStatus,
            String expiryDateStr
    ) {
        if (recallStatus || "RECALLED".equals(currentState)) {
            throw new PackageStateConflictException(
                    "Transfer rejected: package " + packageId + " is RECALLED and non-transferable"
            );
        }
        if ("BLOCKED".equals(currentState)) {
            throw new PackageStateConflictException(
                    "Transfer rejected: package " + packageId + " is BLOCKED and non-transferable"
            );
        }
        if ("EXPIRED".equals(currentState) || isDateExpired(expiryDateStr)) {
            throw new PackageStateConflictException(
                    "Transfer rejected: package " + packageId + " is EXPIRED and non-transferable"
            );
        }
        if ("SOLD".equals(currentState)) {
            throw new PackageStateConflictException(
                    "Transfer rejected: package " + packageId + " is SOLD and non-transferable until returned"
            );
        }
    }

    private void validateSupplyChainTransferHop(
            OrganizationType sourceType,
            OrganizationType destinationType,
            String currentState
    ) {
        Integer sourceTier = SUPPLY_CHAIN_TIER.get(sourceType);
        Integer destinationTier = SUPPLY_CHAIN_TIER.get(destinationType);
        if (sourceTier == null || destinationTier == null) {
            throw new AccessDeniedException("Unsupported supply-chain organization type for transfer");
        }

        if ("RETURNED".equals(currentState)) {
            if (destinationTier >= sourceTier) {
                throw new AccessDeniedException(
                        "Returned package must transfer upstream, not from " + sourceType + " to " + destinationType
                );
            }
            return;
        }

        if (destinationTier <= sourceTier) {
            throw new AccessDeniedException(
                    "Transfer from " + sourceType + " to " + destinationType + " violates forward supply-chain workflow"
            );
        }
    }

    private void validateLifecycleTransition(
            String packageId,
            String currentState,
            boolean recallStatus,
            String expiryDateStr,
            String targetState
    ) {
        if (recallStatus || "RECALLED".equals(currentState)) {
            throw new IllegalArgumentException(
                    "Invalid transition: package " + packageId + " is RECALLED and terminal"
            );
        }
        if (TERMINAL_STATES.contains(currentState)) {
            throw new IllegalArgumentException(
                    "Invalid transition from terminal state " + currentState + " to " + targetState
            );
        }
        if (isDateExpired(expiryDateStr) && !EXPIRED_ALLOWED_TARGETS.contains(targetState)) {
            throw new IllegalArgumentException(
                    "Invalid transition: package " + packageId + " is expired and cannot transition to " + targetState
            );
        }
        if (TERMINAL_STATES.contains(targetState)) {
            return;
        }
        Set<String> allowed = ALLOWED_TRANSITIONS.get(currentState);
        if (allowed == null || !allowed.contains(targetState)) {
            throw new IllegalArgumentException("Invalid transition from " + currentState + " to " + targetState);
        }
    }

    private boolean isDateExpired(String expiryDateStr) {
        if (expiryDateStr == null || expiryDateStr.trim().isEmpty()) {
            return true;
        }
        try {
            LocalDate expiryDate = LocalDate.parse(expiryDateStr.trim());
            LocalDate utcToday = LocalDate.now(ZoneOffset.UTC);
            return expiryDate.isBefore(utcToday);
        } catch (DateTimeParseException ex) {
            // Fail closed when a ledger record has a malformed expiryDate rather than treating it as valid.
            return true;
        }
    }

    private JsonNode fetchLedgerPackage(String packageId) throws GatewayException {
        String rawJson = chaincodeService.queryPackage(packageId);
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            if (node == null || !node.isObject()) {
                throw new IllegalStateException("Malformed ledger payload for package " + packageId);
            }
            return node;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to parse ledger state for package " + packageId, ex);
        }
    }

    private String requireLedgerText(JsonNode node, String fieldName, String packageId) {
        JsonNode field = node.get(fieldName);
        if (field == null || field.isNull() || field.asText("").trim().isEmpty()) {
            throw new IllegalStateException(
                    "Ledger package " + packageId + " is missing required field '" + fieldName + "'"
            );
        }
        return field.asText().trim();
    }

    private User requireAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().trim().isEmpty()) {
            throw new AccessDeniedException("Authentication is required");
        }
        User user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new OrganizationNotApprovedException("User not found: " + auth.getName()));
        if (!user.isEnabled()) {
            throw new OrganizationNotApprovedException("User account is disabled: " + user.getUsername());
        }
        return user;
    }

    private Organization requireApprovedCallerOrganization(User user) {
        Organization org = organizationRepository.findByOwningUser(user)
                .orElseThrow(() -> new OrganizationNotApprovedException("No organization registered for this user"));
        if (org.getApprovalStatus() != OrganizationStatus.APPROVED) {
            throw new OrganizationNotApprovedException(
                    "Organization not approved (status: " + org.getApprovalStatus() + ")"
            );
        }
        if (!user.getRole().name().equals(org.getOrgType().name())) {
            throw new OrganizationNotApprovedException(
                    "User role " + user.getRole() + " does not match organization type " + org.getOrgType()
            );
        }
        return org;
    }

    /**
     * Deterministically resolves an organization identifier by exact Organization.orgName and,
     * as a distinct fallback lookup, exact 1-to-1 owning User.username. Non-approved records are
     * filtered out before checking ambiguity so pending/rejected/suspended registrations cannot
     * block a legitimate approved organization, while still detecting collisions across multiple
     * approved records (including cross-namespace orgName vs username collisions).
     */
    private Organization resolveUniqueApprovedOrganization(String exactIdentifier, String label) {
        Map<Long, Organization> orgNameMatches = new LinkedHashMap<>();
        List<Organization> byName = organizationRepository.findByOrgName(exactIdentifier);
        if (byName != null) {
            for (Organization org : byName) {
                if (org != null && org.getId() != null) {
                    orgNameMatches.put(org.getId(), org);
                }
            }
        }

        Map<Long, Organization> usernameMatches = new LinkedHashMap<>();
        userRepository.findByUsername(exactIdentifier)
                .flatMap(organizationRepository::findByOwningUser)
                .ifPresent(org -> {
                    if (org.getId() != null) {
                        usernameMatches.put(org.getId(), org);
                    }
                });

        if (orgNameMatches.isEmpty() && usernameMatches.isEmpty()) {
            throw new AccessDeniedException(
                    "Unmapped " + label + " '" + exactIdentifier + "': does not match any registered organization"
            );
        }

        Map<Long, Organization> approvedMatches = new LinkedHashMap<>();
        for (Organization org : orgNameMatches.values()) {
            if (org.getApprovalStatus() == OrganizationStatus.APPROVED) {
                approvedMatches.put(org.getId(), org);
            }
        }
        for (Organization org : usernameMatches.values()) {
            if (org.getApprovalStatus() == OrganizationStatus.APPROVED) {
                approvedMatches.put(org.getId(), org);
            }
        }

        if (approvedMatches.isEmpty()) {
            Organization firstNonApproved = !orgNameMatches.isEmpty()
                    ? orgNameMatches.values().iterator().next()
                    : usernameMatches.values().iterator().next();
            throw new OrganizationNotApprovedException(
                    "Resolved " + label + " organization '" + firstNonApproved.getOrgName()
                            + "' is not approved (status: " + firstNonApproved.getApprovalStatus() + ")"
            );
        }
        if (approvedMatches.size() > 1) {
            throw new AccessDeniedException(
                    "Ambiguous " + label + " '" + exactIdentifier
                            + "': matches multiple approved organization records"
            );
        }

        return approvedMatches.values().iterator().next();
    }
}
