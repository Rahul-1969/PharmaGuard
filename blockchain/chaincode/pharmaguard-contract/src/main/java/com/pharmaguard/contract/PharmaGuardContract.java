package com.pharmaguard.contract;

import org.hyperledger.fabric.contract.Context;
import org.hyperledger.fabric.contract.ContractInterface;
import org.hyperledger.fabric.contract.annotation.Contract;
import org.hyperledger.fabric.contract.annotation.Default;
import org.hyperledger.fabric.contract.annotation.Info;
import org.hyperledger.fabric.contract.annotation.Transaction;
import org.hyperledger.fabric.shim.ChaincodeException;

import com.owlike.genson.Genson;
import com.pharmaguard.contract.model.Package;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@Contract(
    name = "PharmaGuardContract",
    info = @Info(
        title = "PharmaGuard Contract",
        description = "Smart contract for PharmaGuard pharmaceutical package provenance and lifecycle integrity",
        version = "1.0-SNAPSHOT"
    )
)
@Default
public final class PharmaGuardContract implements ContractInterface {

    private final Genson genson = new Genson();

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = new HashMap<>();
    private static final Set<String> TERMINAL_STATES = Set.of("RECALLED", "EXPIRED", "BLOCKED");
    private static final Set<String> EXPIRED_ALLOWED_TARGETS = Set.of("EXPIRED", "RECALLED", "BLOCKED");
    private static final Set<String> KNOWN_STATES = Set.of(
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

    static {
        // Documented interpretation of the spec section 5, open to future revision.
        // NOTE: SOLD -> RETURNED -> AVAILABLE remains an explicit supply-chain return path in this table.
        // Under the current single-identity Fabric gateway (Org1MSP Admin), chaincode cannot distinguish
        // an authorized QA return/release actor from other backend-mediated callers; per-actor MSP/CA enforcement is deferred.
        ALLOWED_TRANSITIONS.put("REGISTERED", Set.of("MANUFACTURED"));
        ALLOWED_TRANSITIONS.put("MANUFACTURED", Set.of("DISPATCHED"));
        ALLOWED_TRANSITIONS.put("DISPATCHED", Set.of("RECEIVED"));
        ALLOWED_TRANSITIONS.put("RECEIVED", Set.of("AVAILABLE"));
        ALLOWED_TRANSITIONS.put("AVAILABLE", Set.of("SOLD"));
        ALLOWED_TRANSITIONS.put("SOLD", Set.of("RETURNED"));
        ALLOWED_TRANSITIONS.put("RETURNED", Set.of("AVAILABLE"));

        // Terminal states: no outbound transitions allowed out of these states once entered
        ALLOWED_TRANSITIONS.put("RECALLED", Set.of());
        ALLOWED_TRANSITIONS.put("EXPIRED", Set.of());
        ALLOWED_TRANSITIONS.put("BLOCKED", Set.of());
    }

    public PharmaGuardContract() {}

    @Transaction(intent = Transaction.TYPE.SUBMIT)
    public String createPackage(final Context ctx, final String packageId, final String productId, final String batchId, final String manufacturer, final String manufacturingDate, final String expiryDate) {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String cleanProductId = requireNonBlank(productId, "productId");
        String cleanBatchId = requireNonBlank(batchId, "batchId");
        String cleanManufacturer = requireNonBlank(manufacturer, "manufacturer");
        String cleanMfgDate = requireNonBlank(manufacturingDate, "manufacturingDate");
        String cleanExpiryDate = requireNonBlank(expiryDate, "expiryDate");

        LocalDate parsedMfgDate = parseIsoDate(cleanMfgDate, "manufacturingDate");
        LocalDate parsedExpiryDate = parseIsoDate(cleanExpiryDate, "expiryDate");
        if (parsedExpiryDate.isBefore(parsedMfgDate)) {
            throw new ChaincodeException("Invalid dates: expiryDate cannot be before manufacturingDate", "INVALID_DATES");
        }

        String packageState = ctx.getStub().getStringState(cleanPackageId);
        if (packageState != null && !packageState.isEmpty()) {
            throw new ChaincodeException("Package " + cleanPackageId + " already exists", "PACKAGE_ALREADY_EXISTS");
        }

        Package newPackage = new Package(
            cleanPackageId,
            cleanProductId,
            cleanBatchId,
            cleanManufacturer,
            cleanMfgDate,
            cleanExpiryDate,
            cleanManufacturer,
            "REGISTERED",
            false
        );
        String packageJson = genson.serialize(newPackage);
        ctx.getStub().putStringState(cleanPackageId, packageJson);

        return packageJson;
    }

    @Transaction(intent = Transaction.TYPE.SUBMIT)
    public String transferPackage(final Context ctx, final String packageId, final String expectedCurrentOwner, final String newOwner) {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String cleanExpectedOwner = requireNonBlank(expectedCurrentOwner, "expectedCurrentOwner");
        String cleanNewOwner = requireNonBlank(newOwner, "newOwner");

        Package pkg = loadPackage(ctx, cleanPackageId);
        String currentState = pkg.getCurrentState();

        // Enforce lifecycle and terminal-state locks before custody changes.
        if (pkg.isRecallStatus() || "RECALLED".equals(currentState)) {
            throw new ChaincodeException("Transfer rejected: package " + cleanPackageId + " is RECALLED and non-transferable", "PACKAGE_RECALLED");
        }
        if ("BLOCKED".equals(currentState)) {
            throw new ChaincodeException("Transfer rejected: package " + cleanPackageId + " is BLOCKED and non-transferable", "PACKAGE_BLOCKED");
        }
        LocalDate txDate = getTxDate(ctx);
        if ("EXPIRED".equals(currentState) || isExpiredByDate(pkg, txDate)) {
            throw new ChaincodeException("Transfer rejected: package " + cleanPackageId + " is EXPIRED and non-transferable", "PACKAGE_EXPIRED");
        }
        if ("SOLD".equals(currentState)) {
            throw new ChaincodeException("Transfer rejected: package " + cleanPackageId + " is in state SOLD and non-transferable until returned", "PACKAGE_NON_TRANSFERABLE");
        }

        // NOTE: Because the Spring Boot gateway currently submits all transactions with a single shared
        // Org1MSP Admin identity, ctx.getClientIdentity() cannot authenticate the end-user organization.
        // expectedCurrentOwner is checked solely against the ledger-recorded currentOwner as a state precondition.
        String recordedOwner = pkg.getCurrentOwner();
        if (recordedOwner == null || !recordedOwner.equals(cleanExpectedOwner)) {
            throw new ChaincodeException("Transfer rejected: package is owned by " + recordedOwner + ", not " + cleanExpectedOwner, "UNAUTHORIZED_TRANSFER");
        }
        if (recordedOwner.equals(cleanNewOwner)) {
            throw new ChaincodeException("Transfer rejected: newOwner must be different from currentOwner (" + recordedOwner + ")", "SELF_TRANSFER_REJECTED");
        }

        Package updatedPackage = new Package(
            pkg.getPackageId(),
            pkg.getProductId(),
            pkg.getBatchId(),
            pkg.getManufacturer(),
            pkg.getManufacturingDate(),
            pkg.getExpiryDate(),
            cleanNewOwner,
            pkg.getCurrentState(),
            pkg.isRecallStatus()
        );
        String updatedPackageJson = genson.serialize(updatedPackage);
        ctx.getStub().putStringState(cleanPackageId, updatedPackageJson);

        return updatedPackageJson;
    }

    @Transaction(intent = Transaction.TYPE.SUBMIT)
    public String updatePackageState(
        final Context ctx,
        final String packageId,
        final String expectedCurrentOwner,
        final String expectedCurrentState,
        final String newState
    ) {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String cleanExpectedOwner = requireNonBlank(expectedCurrentOwner, "expectedCurrentOwner");
        String cleanExpectedState = requireNonBlank(expectedCurrentState, "expectedCurrentState");
        String cleanNewState = requireNonBlank(newState, "newState");

        if (!KNOWN_STATES.contains(cleanExpectedState)) {
            throw new ChaincodeException("Invalid state: " + cleanExpectedState + " is not a recognized lifecycle state", "INVALID_STATE");
        }
        if (!KNOWN_STATES.contains(cleanNewState)) {
            throw new ChaincodeException("Invalid state: " + cleanNewState + " is not a recognized lifecycle state", "INVALID_STATE");
        }

        Package pkg = loadPackage(ctx, cleanPackageId);
        String recordedOwner = pkg.getCurrentOwner();
        String currentState = pkg.getCurrentState();

        // Atomic TOCTOU preconditions checked inside the endorsing transaction read/write set.
        // Note: FabricGatewayConfig still signs with shared Org1MSP Admin identity; expectedCurrentOwner
        // prevents stale-snapshot interleaving rather than cryptographically identifying the end-user.
        if (recordedOwner == null || !recordedOwner.equals(cleanExpectedOwner)) {
            throw new ChaincodeException(
                "State update rejected: stale owner precondition mismatch (ledger owner is " + recordedOwner + ", expected " + cleanExpectedOwner + ")",
                "STALE_OWNER_PRECONDITION"
            );
        }
        if (currentState == null || !currentState.equals(cleanExpectedState)) {
            throw new ChaincodeException(
                "State update rejected: stale state precondition mismatch (ledger state is " + currentState + ", expected " + cleanExpectedState + ")",
                "STALE_STATE_PRECONDITION"
            );
        }

        // Keep recallStatus flag and RECALLED terminal state strictly synchronized.
        if (pkg.isRecallStatus() || "RECALLED".equals(currentState)) {
            throw new ChaincodeException("Invalid transition: package " + cleanPackageId + " is RECALLED and terminal", "PACKAGE_RECALLED");
        }

        LocalDate txDate = getTxDate(ctx);
        if (isExpiredByDate(pkg, txDate) && !EXPIRED_ALLOWED_TARGETS.contains(cleanNewState)) {
            throw new ChaincodeException("Invalid transition: package " + cleanPackageId + " is expired and cannot transition to " + cleanNewState, "PACKAGE_EXPIRED");
        }

        if (!isTransitionAllowed(currentState, cleanNewState)) {
            throw new ChaincodeException("Invalid transition from " + currentState + " to " + cleanNewState, "INVALID_STATE_TRANSITION");
        }

        boolean updatedRecallStatus = pkg.isRecallStatus() || "RECALLED".equals(cleanNewState);
        Package updatedPackage = new Package(
            pkg.getPackageId(),
            pkg.getProductId(),
            pkg.getBatchId(),
            pkg.getManufacturer(),
            pkg.getManufacturingDate(),
            pkg.getExpiryDate(),
            recordedOwner,
            cleanNewState,
            updatedRecallStatus
        );
        String updatedPackageJson = genson.serialize(updatedPackage);
        ctx.getStub().putStringState(cleanPackageId, updatedPackageJson);

        return updatedPackageJson;
    }

    private boolean isTransitionAllowed(String currentState, String targetState) {
        // Terminal states cannot transition to any state, including themselves
        if (TERMINAL_STATES.contains(currentState)) {
            return false;
        }

        // ANY non-terminal state -> RECALLED, EXPIRED, BLOCKED
        if (TERMINAL_STATES.contains(targetState)) {
            return true;
        }

        Set<String> allowedTargets = ALLOWED_TRANSITIONS.get(currentState);
        return allowedTargets != null && allowedTargets.contains(targetState);
    }

    @Transaction(intent = Transaction.TYPE.EVALUATE)
    public String queryPackage(final Context ctx, final String packageId) {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        String packageState = ctx.getStub().getStringState(cleanPackageId);
        if (packageState == null || packageState.isEmpty()) {
            throw new ChaincodeException("Package " + cleanPackageId + " does not exist", "PACKAGE_NOT_FOUND");
        }
        return packageState;
    }

    @Transaction(intent = Transaction.TYPE.EVALUATE)
    public String verifyPackage(final Context ctx, final String packageId, final String verifyingParty) {
        String cleanPackageId = requireNonBlank(packageId, "packageId");
        Package pkg = loadPackage(ctx, cleanPackageId);
        String actualOwner = pkg.getCurrentOwner();

        Map<String, String> response = new HashMap<>();
        response.put("packageId", cleanPackageId);
        response.put("recordedOwner", actualOwner);
        response.put("verifyingParty", verifyingParty);

        // 1. Provenance Check
        // This detects a digital provenance/identity inconsistency that MAY indicate a cloned
        // or counterfeit package, and does NOT constitute chemical or physical proof of counterfeiting.
        if (verifyingParty == null || verifyingParty.trim().isEmpty()) {
            response.put("provenanceStatus", "NOT_CHECKED");
        } else {
            boolean provenanceVerified = actualOwner != null && actualOwner.equals(verifyingParty.trim());
            if (provenanceVerified) {
                response.put("provenanceStatus", "VERIFIED");
            } else {
                response.put("provenanceStatus", "PROVENANCE_CONFLICT");
            }
        }

        // 2. Expiry Check
        // Use ctx.getStub().getTxTimestamp() for deterministic date evaluation across all endorsing peers.
        // DO NOT use system wall-clock time (e.g. LocalDate.now()) as this breaks chaincode consensus.
        LocalDate txDate = getTxDate(ctx);
        boolean isExpired = isExpiredByDate(pkg, txDate);
        if (isExpired) {
            response.put("expiryStatus", "EXPIRED");
        } else {
            response.put("expiryStatus", "VALID");
        }

        // 3. Recall Check
        boolean isRecalled = "RECALLED".equals(pkg.getCurrentState()) || pkg.isRecallStatus();
        boolean isBlocked = "BLOCKED".equals(pkg.getCurrentState());
        if (isRecalled) {
            response.put("recallStatus", "RECALLED");
        } else if (isBlocked) {
            response.put("recallStatus", "BLOCKED");
        } else {
            response.put("recallStatus", "NOT_RECALLED");
        }

        // Combined Message
        String recallMsg = isRecalled ? "RECALLED" : (isBlocked ? "BLOCKED" : "CLEAR");
        String provStatus = response.get("provenanceStatus");
        String provMsg = "NOT_CHECKED".equals(provStatus) ? "NOT CHECKED" : ("VERIFIED".equals(provStatus) ? "OK" : "CONFLICT");
        String message = String.format("Provenance: %s | Expiry: %s | Recall: %s",
            provMsg,
            isExpired ? "EXPIRED" : "VALID",
            recallMsg);
        response.put("message", message);

        return genson.serialize(response);
    }

    private Package loadPackage(final Context ctx, final String packageId) {
        String packageState = ctx.getStub().getStringState(packageId);
        if (packageState == null || packageState.isEmpty()) {
            throw new ChaincodeException("Package " + packageId + " does not exist", "PACKAGE_NOT_FOUND");
        }
        return genson.deserialize(packageState, Package.class);
    }

    private String requireNonBlank(final String value, final String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new ChaincodeException("Invalid input: " + fieldName + " must not be null or blank", "INVALID_INPUT");
        }
        return value.trim();
    }

    private LocalDate parseIsoDate(final String dateValue, final String fieldName) {
        try {
            return LocalDate.parse(dateValue);
        } catch (DateTimeParseException ex) {
            throw new ChaincodeException("Invalid input: " + fieldName + " must be a valid ISO-8601 date (yyyy-MM-dd)", "INVALID_DATE");
        }
    }

    private LocalDate getTxDate(final Context ctx) {
        Instant txInstant = ctx.getStub().getTxTimestamp();
        if (txInstant == null) {
            throw new ChaincodeException("Transaction timestamp is unavailable", "INVALID_TX_TIMESTAMP");
        }
        return txInstant.atZone(ZoneId.of("UTC")).toLocalDate();
    }

    private boolean isExpiredByDate(final Package pkg, final LocalDate txDate) {
        LocalDate expiryDate = parseIsoDate(requireNonBlank(pkg.getExpiryDate(), "expiryDate"), "expiryDate");
        return expiryDate.isBefore(txDate);
    }
}
