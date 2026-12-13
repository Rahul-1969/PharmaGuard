package com.pharmaguard.contract;

import com.owlike.genson.Genson;
import com.pharmaguard.contract.model.Package;
import org.hyperledger.fabric.contract.Context;
import org.hyperledger.fabric.shim.ChaincodeException;
import org.hyperledger.fabric.shim.ChaincodeStub;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PharmaGuardContractSecurityTest {

    private static final Instant TX_TIME = Instant.parse("2026-11-27T12:00:00Z");

    private final Genson genson = new Genson();
    private PharmaGuardContract contract;
    private Context ctx;
    private ChaincodeStub stub;
    private Map<String, String> ledgerState;

    @BeforeEach
    void setUp() {
        contract = new PharmaGuardContract();
        ctx = mock(Context.class);
        stub = mock(ChaincodeStub.class);
        ledgerState = new HashMap<>();

        when(ctx.getStub()).thenReturn(stub);
        when(stub.getTxTimestamp()).thenReturn(TX_TIME);
        when(stub.getStringState(anyString())).thenAnswer(invocation -> ledgerState.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            ledgerState.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(stub).putStringState(anyString(), anyString());
    }

    private Package deserializePackage(String json) {
        return genson.deserialize(json, Package.class);
    }

    private void seedValidPackage(String packageId, String owner) {
        contract.createPackage(ctx, packageId, "PROD-100", "BATCH-100", owner, "2026-01-01", "2028-12-31");
    }

    // --- Creation & Input Validation Tests ---

    @Test
    void createPackage_validInputs_setsInitialStateAndPreservesFields() {
        String json = contract.createPackage(ctx, "PKG-001", "PROD-1", "BATCH-1", "OrgManufacturer", "2026-01-10", "2027-01-10");
        Package pkg = deserializePackage(json);

        assertEquals("PKG-001", pkg.getPackageId());
        assertEquals("PROD-1", pkg.getProductId());
        assertEquals("BATCH-1", pkg.getBatchId());
        assertEquals("OrgManufacturer", pkg.getManufacturer());
        assertEquals("OrgManufacturer", pkg.getCurrentOwner());
        assertEquals("2026-01-10", pkg.getManufacturingDate());
        assertEquals("2027-01-10", pkg.getExpiryDate());
        assertEquals("REGISTERED", pkg.getCurrentState());
        assertFalse(pkg.isRecallStatus());
    }

    @Test
    void createPackage_expiryBeforeManufacturingDate_fails() {
        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.createPackage(ctx, "PKG-BAD-DATE", "PROD-1", "BATCH-1", "OrgA", "2026-05-10", "2026-05-01")
        );
        assertEquals("INVALID_DATES", ex.getPayload() != null ? new String(ex.getPayload()) : null);
        assertTrue(ex.getMessage().contains("expiryDate cannot be before manufacturingDate"));
    }

    @Test
    void createPackage_blankField_fails() {
        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.createPackage(ctx, "PKG-BLANK", " ", "BATCH-1", "OrgA", "2026-01-01", "2027-01-01")
        );
        assertTrue(ex.getMessage().contains("productId"));
    }

    // --- Ownership Tests ---

    @Test
    void transferPackage_validOwner_succeedsAndPreservesImmutableFields() {
        seedValidPackage("PKG-OWN-1", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-OWN-1", "ManufacturerA", "REGISTERED", "MANUFACTURED");

        String updatedJson = contract.transferPackage(ctx, "PKG-OWN-1", "ManufacturerA", "DistributorB");
        Package updated = deserializePackage(updatedJson);

        assertEquals("PKG-OWN-1", updated.getPackageId());
        assertEquals("PROD-100", updated.getProductId());
        assertEquals("BATCH-100", updated.getBatchId());
        assertEquals("ManufacturerA", updated.getManufacturer());
        assertEquals("2026-01-01", updated.getManufacturingDate());
        assertEquals("2028-12-31", updated.getExpiryDate());
        assertEquals("DistributorB", updated.getCurrentOwner());
        assertEquals("MANUFACTURED", updated.getCurrentState());
        assertFalse(updated.isRecallStatus());
    }

    @Test
    void transferPackage_wrongExpectedCurrentOwner_fails() {
        seedValidPackage("PKG-OWN-2", "ManufacturerA");

        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-OWN-2", "FakeDistributor", "DistributorB")
        );
        assertTrue(ex.getMessage().contains("Transfer rejected"));
        assertTrue(ex.getMessage().contains("ManufacturerA"));
    }

    @Test
    void transferPackage_selfTransfer_fails() {
        seedValidPackage("PKG-OWN-3", "ManufacturerA");

        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-OWN-3", "ManufacturerA", "ManufacturerA")
        );
        assertTrue(ex.getMessage().contains("Transfer rejected"));
        assertTrue(ex.getMessage().contains("different from currentOwner"));
    }

    @Test
    void transferPackage_blankExpectedOwnerOrNewOwner_fails() {
        seedValidPackage("PKG-OWN-4", "ManufacturerA");

        assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-OWN-4", " ", "DistributorB")
        );
        assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-OWN-4", "ManufacturerA", "")
        );
    }

    @Test
    void transferPackage_nonexistentPackage_fails() {
        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-MISSING", "ManufacturerA", "DistributorB")
        );
        assertTrue(ex.getMessage().contains("does not exist"));
    }

    // --- Atomic Precondition & Lifecycle Integrity Tests ---

    @Test
    void updatePackageState_correctExpectedOwnerAndState_succeeds() {
        seedValidPackage("PKG-LIFE-1", "ManufacturerA");

        assertEquals("MANUFACTURED", deserializePackage(contract.updatePackageState(ctx, "PKG-LIFE-1", "ManufacturerA", "REGISTERED", "MANUFACTURED")).getCurrentState());
        assertEquals("DISPATCHED", deserializePackage(contract.updatePackageState(ctx, "PKG-LIFE-1", "ManufacturerA", "MANUFACTURED", "DISPATCHED")).getCurrentState());
        assertEquals("RECEIVED", deserializePackage(contract.updatePackageState(ctx, "PKG-LIFE-1", "ManufacturerA", "DISPATCHED", "RECEIVED")).getCurrentState());
        assertEquals("AVAILABLE", deserializePackage(contract.updatePackageState(ctx, "PKG-LIFE-1", "ManufacturerA", "RECEIVED", "AVAILABLE")).getCurrentState());
        assertEquals("SOLD", deserializePackage(contract.updatePackageState(ctx, "PKG-LIFE-1", "ManufacturerA", "AVAILABLE", "SOLD")).getCurrentState());
    }

    @Test
    void updatePackageState_wrongExpectedOwner_failsBeforeWrite() {
        seedValidPackage("PKG-PRE-OWN", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-PRE-OWN", "ManufacturerA", "REGISTERED", "MANUFACTURED");
        contract.transferPackage(ctx, "PKG-PRE-OWN", "ManufacturerA", "DistributorB");

        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-PRE-OWN", "ManufacturerA", "MANUFACTURED", "DISPATCHED")
        );
        assertEquals("STALE_OWNER_PRECONDITION", ex.getPayload() != null ? new String(ex.getPayload()) : null);
        assertTrue(ex.getMessage().contains("stale owner precondition mismatch"));
        assertEquals("MANUFACTURED", deserializePackage(ledgerState.get("PKG-PRE-OWN")).getCurrentState());
    }

    @Test
    void updatePackageState_wrongExpectedState_failsBeforeWrite() {
        seedValidPackage("PKG-PRE-ST", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-PRE-ST", "ManufacturerA", "REGISTERED", "MANUFACTURED");

        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-PRE-ST", "ManufacturerA", "REGISTERED", "DISPATCHED")
        );
        assertEquals("STALE_STATE_PRECONDITION", ex.getPayload() != null ? new String(ex.getPayload()) : null);
        assertTrue(ex.getMessage().contains("stale state precondition mismatch"));
        assertEquals("MANUFACTURED", deserializePackage(ledgerState.get("PKG-PRE-ST")).getCurrentState());
    }

    @Test
    void updatePackageState_invalidSkippedTransition_fails() {
        seedValidPackage("PKG-LIFE-2", "ManufacturerA");

        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-LIFE-2", "ManufacturerA", "REGISTERED", "SOLD")
        );
        assertTrue(ex.getMessage().contains("Invalid transition from REGISTERED to SOLD"));
    }

    @Test
    void updatePackageState_recallSynchronizesRecallStatusAndBlocksOutTransitions() {
        seedValidPackage("PKG-REC-1", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-REC-1", "ManufacturerA", "REGISTERED", "MANUFACTURED");

        Package recalled = deserializePackage(contract.updatePackageState(ctx, "PKG-REC-1", "ManufacturerA", "MANUFACTURED", "RECALLED"));
        assertEquals("RECALLED", recalled.getCurrentState());
        assertTrue(recalled.isRecallStatus());

        ChaincodeException nextEx = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-REC-1", "ManufacturerA", "RECALLED", "DISPATCHED")
        );
        assertTrue(nextEx.getMessage().contains("RECALLED"));

        ChaincodeException selfEx = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-REC-1", "ManufacturerA", "RECALLED", "RECALLED")
        );
        assertTrue(selfEx.getMessage().contains("RECALLED"));
    }

    @Test
    void updatePackageState_transitionsOutOfExpiredAndBlocked_fail() {
        seedValidPackage("PKG-EXP-TERM", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-EXP-TERM", "ManufacturerA", "REGISTERED", "EXPIRED");
        assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-EXP-TERM", "ManufacturerA", "EXPIRED", "AVAILABLE")
        );

        seedValidPackage("PKG-BLK-TERM", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-BLK-TERM", "ManufacturerA", "REGISTERED", "BLOCKED");
        assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-BLK-TERM", "ManufacturerA", "BLOCKED", "AVAILABLE")
        );
    }

    @Test
    void updatePackageState_unrecognizedState_fails() {
        seedValidPackage("PKG-UNK-1", "ManufacturerA");
        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-UNK-1", "ManufacturerA", "REGISTERED", "TAMPERED")
        );
        assertTrue(ex.getMessage().contains("not a recognized lifecycle state"));
    }

    @Test
    void transferPackage_terminalAndPostSaleStates_fail() {
        seedValidPackage("PKG-TERM-REC", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-TERM-REC", "ManufacturerA", "REGISTERED", "RECALLED");
        assertTrue(assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-TERM-REC", "ManufacturerA", "DistributorB")
        ).getMessage().contains("RECALLED"));

        seedValidPackage("PKG-TERM-EXP", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-TERM-EXP", "ManufacturerA", "REGISTERED", "EXPIRED");
        assertTrue(assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-TERM-EXP", "ManufacturerA", "DistributorB")
        ).getMessage().contains("EXPIRED"));

        seedValidPackage("PKG-TERM-BLK", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-TERM-BLK", "ManufacturerA", "REGISTERED", "BLOCKED");
        assertTrue(assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-TERM-BLK", "ManufacturerA", "DistributorB")
        ).getMessage().contains("BLOCKED"));

        seedValidPackage("PKG-TERM-SOLD", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-TERM-SOLD", "ManufacturerA", "REGISTERED", "MANUFACTURED");
        contract.updatePackageState(ctx, "PKG-TERM-SOLD", "ManufacturerA", "MANUFACTURED", "DISPATCHED");
        contract.updatePackageState(ctx, "PKG-TERM-SOLD", "ManufacturerA", "DISPATCHED", "RECEIVED");
        contract.updatePackageState(ctx, "PKG-TERM-SOLD", "ManufacturerA", "RECEIVED", "AVAILABLE");
        contract.updatePackageState(ctx, "PKG-TERM-SOLD", "ManufacturerA", "AVAILABLE", "SOLD");
        assertTrue(assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-TERM-SOLD", "ManufacturerA", "DistributorB")
        ).getMessage().contains("SOLD"));
    }

    @Test
    void transferPackage_andForwardTransitions_pastExpiryDate_failDeterministically() {
        contract.createPackage(ctx, "PKG-DATE-EXP", "PROD-1", "BATCH-1", "ManufacturerA", "2020-01-01", "2026-11-26");

        ChaincodeException transferEx = assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-DATE-EXP", "ManufacturerA", "DistributorB")
        );
        assertTrue(transferEx.getMessage().contains("EXPIRED"));

        ChaincodeException stateEx = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-DATE-EXP", "ManufacturerA", "REGISTERED", "MANUFACTURED")
        );
        assertTrue(stateEx.getMessage().contains("expired"));

        Package markedExpired = deserializePackage(contract.updatePackageState(ctx, "PKG-DATE-EXP", "ManufacturerA", "REGISTERED", "EXPIRED"));
        assertEquals("EXPIRED", markedExpired.getCurrentState());
    }

    @Test
    void verifyPackage_detectsRecallFlagEvenWithoutRecalledState() {
        Package desynced = new Package(
            "PKG-FLAG-REC", "PROD-1", "BATCH-1", "ManufacturerA",
            "2026-01-01", "2028-12-31", "ManufacturerA", "AVAILABLE", true
        );
        ledgerState.put("PKG-FLAG-REC", genson.serialize(desynced));

        assertTrue(assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-FLAG-REC", "ManufacturerA", "DistributorB")
        ).getMessage().contains("RECALLED"));

        assertTrue(assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-FLAG-REC", "ManufacturerA", "AVAILABLE", "SOLD")
        ).getMessage().contains("RECALLED"));

        @SuppressWarnings("unchecked")
        Map<String, Object> verified = genson.deserialize(
            contract.verifyPackage(ctx, "PKG-FLAG-REC", "ManufacturerA"), Map.class
        );
        assertEquals("RECALLED", verified.get("recallStatus"));
    }

    @Test
    void missingTxTimestamp_failsWithoutWallClockFallback() {
        seedValidPackage("PKG-NO-TS", "ManufacturerA");
        when(stub.getTxTimestamp()).thenReturn(null);

        ChaincodeException ex = assertThrows(ChaincodeException.class, () ->
            contract.verifyPackage(ctx, "PKG-NO-TS", "ManufacturerA")
        );
        assertTrue(ex.getMessage().contains("Transaction timestamp is unavailable"));
    }

    @Test
    void updatePackageState_downstreamCustodyRecallAndBlock_enforcesPreconditionsAndTerminalLock() {
        seedValidPackage("PKG-AUTH-CHAIN-1", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-1", "ManufacturerA", "REGISTERED", "MANUFACTURED");
        contract.transferPackage(ctx, "PKG-AUTH-CHAIN-1", "ManufacturerA", "DistributorB");
        contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-1", "DistributorB", "MANUFACTURED", "DISPATCHED");
        contract.transferPackage(ctx, "PKG-AUTH-CHAIN-1", "DistributorB", "PharmacyC");

        ChaincodeException staleEx = assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-1", "DistributorB", "DISPATCHED", "RECALLED")
        );
        assertEquals("STALE_OWNER_PRECONDITION", staleEx.getPayload() != null ? new String(staleEx.getPayload()) : null);

        Package recalled = deserializePackage(
            contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-1", "PharmacyC", "DISPATCHED", "RECALLED")
        );
        assertEquals("RECALLED", recalled.getCurrentState());
        assertTrue(recalled.isRecallStatus());
        assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-1", "PharmacyC", "RECALLED", "BLOCKED")
        );
        assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-AUTH-CHAIN-1", "PharmacyC", "DistributorB")
        );

        seedValidPackage("PKG-AUTH-CHAIN-2", "ManufacturerA");
        contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-2", "ManufacturerA", "REGISTERED", "MANUFACTURED");
        contract.transferPackage(ctx, "PKG-AUTH-CHAIN-2", "ManufacturerA", "DistributorB");

        Package blocked = deserializePackage(
            contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-2", "DistributorB", "MANUFACTURED", "BLOCKED")
        );
        assertEquals("BLOCKED", blocked.getCurrentState());
        assertFalse(blocked.isRecallStatus());
        assertThrows(ChaincodeException.class, () ->
            contract.updatePackageState(ctx, "PKG-AUTH-CHAIN-2", "DistributorB", "BLOCKED", "RECALLED")
        );
        assertThrows(ChaincodeException.class, () ->
            contract.transferPackage(ctx, "PKG-AUTH-CHAIN-2", "DistributorB", "WholesalerC")
        );
    }
}
