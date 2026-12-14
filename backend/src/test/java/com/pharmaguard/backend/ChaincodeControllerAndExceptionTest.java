package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.ChaincodeTestController;
import com.pharmaguard.backend.controller.ManufacturerDashboardController;
import com.pharmaguard.backend.dto.CreatePackageRequest;
import com.pharmaguard.backend.dto.TransferPackageRequest;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.exception.DuplicateOrganizationException;
import com.pharmaguard.backend.exception.OrganizationNotApprovedException;
import com.pharmaguard.backend.exception.PackageStateConflictException;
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
import com.pharmaguard.backend.service.PackageAuthorizationService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.EndorseException;
import org.hyperledger.fabric.client.GatewayException;
import org.hyperledger.fabric.protos.gateway.ErrorDetail;
import org.hyperledger.fabric.protos.peer.TxValidationCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import org.mockito.ArgumentMatchers;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChaincodeControllerAndExceptionTest {

        private PharmaGuardChaincodeService chaincodeService;
        private UserRepository userRepository;
        private OrganizationRepository organizationRepository;
        private ManufacturerPackageRepository manufacturerPackageRepository;
        private PackageAuthorizationService packageAuthorizationService;
        private ChaincodeTestController controller;
        private ChaincodeExceptionHandler exceptionHandler;

        @BeforeEach
        void setUp() {
                chaincodeService = mock(PharmaGuardChaincodeService.class);
                userRepository = mock(UserRepository.class);
                organizationRepository = mock(OrganizationRepository.class);
                manufacturerPackageRepository = mock(ManufacturerPackageRepository.class);
                packageAuthorizationService = new PackageAuthorizationService(
                                userRepository, organizationRepository, chaincodeService);
                controller = new ChaincodeTestController(
                                chaincodeService,
                                packageAuthorizationService,
                                userRepository,
                                organizationRepository,
                                manufacturerPackageRepository);
                exceptionHandler = new ChaincodeExceptionHandler();

                User adminUser = new User();
                adminUser.setUsername("test_admin");
                adminUser.setRole(Role.ADMIN);
                when(userRepository.findByUsername("test_admin")).thenReturn(Optional.of(adminUser));
                SecurityContextHolder.getContext().setAuthentication(
                                new UsernamePasswordAuthenticationToken("test_admin", null, List.of()));
        }

        @AfterEach
        void tearDown() {
                SecurityContextHolder.clearContext();
        }

        @Test
        void testCreatePackage_blankFieldOrInvalidDates_rejectsBeforeCallingChaincode() {
                CreatePackageRequest req = new CreatePackageRequest();
                req.setPackageId("PKG-1");
                req.setProductId("PROD-1");
                req.setBatchId("BATCH-1");
                req.setManufacturer("OrgA");
                req.setManufacturingDate("2026-06-01");
                req.setExpiryDate("2026-05-01");

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                                () -> controller.testCreatePackage(req));
                assertTrue(ex.getMessage().contains("expiryDate cannot be before manufacturingDate"));
                verifyNoInteractions(chaincodeService);
        }

        @Test
        void testTransferPackage_selfTransferAndMismatchedBodyPackageId_rejectBeforeCallingChaincode() {
                TransferPackageRequest selfReq = new TransferPackageRequest("PKG-1", "OrgA", "OrgA");
                IllegalArgumentException selfEx = assertThrows(IllegalArgumentException.class,
                                () -> controller.testTransferPackage("PKG-1", selfReq));
                assertTrue(selfEx.getMessage().contains("newOwner must be different from currentOwner"));

                TransferPackageRequest mismatchReq = new TransferPackageRequest("PKG-OTHER", "OrgA", "OrgB");
                IllegalArgumentException mismatchEx = assertThrows(IllegalArgumentException.class,
                                () -> controller.testTransferPackage("PKG-1", mismatchReq));
                assertTrue(mismatchEx.getMessage().contains("does not match path packageId"));
                verifyNoInteractions(chaincodeService);
        }

        @Test
        void testUpdatePackageState_unknownState_rejectsBeforeCallingChaincode() {
                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                                () -> controller.testUpdatePackageState("PKG-1", "INVALID_STATE_NAME"));
                assertTrue(ex.getMessage().contains("Invalid package state"));
                verifyNoInteractions(chaincodeService);
        }

        @Test
        void exceptionHandler_mapsChaincodeAndConflictRejectionsTo4xx() {
                EndorseException recalledTransferEx = mock(EndorseException.class);
                ErrorDetail detail = ErrorDetail.newBuilder()
                                .setMessage("chaincode response 500, Transfer rejected: package PKG-1 is RECALLED and non-transferable")
                                .build();
                when(recalledTransferEx.getDetails()).thenReturn(List.of(detail));
                when(recalledTransferEx.getMessage()).thenReturn("Endorsement failed");

                ResponseEntity<Map<String, String>> conflictResp = exceptionHandler
                                .handleEndorseException(recalledTransferEx);
                assertEquals(HttpStatus.CONFLICT, conflictResp.getStatusCode());
                assertEquals("Conflict: Transfer rejected", conflictResp.getBody().get("error"));

                EndorseException invalidTransitionEx = mock(EndorseException.class);
                ErrorDetail invalidStateDetail = ErrorDetail.newBuilder()
                                .setMessage("Invalid transition: package PKG-1 is RECALLED and terminal")
                                .build();
                when(invalidTransitionEx.getDetails()).thenReturn(List.of(invalidStateDetail));
                when(invalidTransitionEx.getMessage()).thenReturn("Endorsement failed");

                ResponseEntity<Map<String, String>> badReqResp = exceptionHandler
                                .handleEndorseException(invalidTransitionEx);
                assertEquals(HttpStatus.BAD_REQUEST, badReqResp.getStatusCode());

                GatewayException invalidInputGw = mock(GatewayException.class);
                when(invalidInputGw.getMessage()).thenReturn("Invalid input: packageId must not be null or blank");
                ResponseEntity<Map<String, String>> gwBadReq = exceptionHandler.handleGatewayException(invalidInputGw);
                assertEquals(HttpStatus.BAD_REQUEST, gwBadReq.getStatusCode());

                ResponseEntity<Map<String, String>> stateConflict = exceptionHandler.handlePackageStateConflict(
                                new PackageStateConflictException(
                                                "Client-supplied currentOwner does not match authoritative ledger"));
                assertEquals(HttpStatus.CONFLICT, stateConflict.getStatusCode());

                ResponseEntity<Map<String, String>> dupOrg = exceptionHandler.handleDuplicateOrganization(
                                new DuplicateOrganizationException("An organization with this name is already registered"));
                assertEquals(HttpStatus.CONFLICT, dupOrg.getStatusCode());

                ResponseEntity<Map<String, String>> dbDup = exceptionHandler.handleDataIntegrityViolation(
                                new org.springframework.dao.DataIntegrityViolationException("duplicate key uk_org_name"));
                assertEquals(HttpStatus.CONFLICT, dbDup.getStatusCode());
                assertEquals("The request conflicts with an existing registered record", dbDup.getBody().get("details"));
        }

        @Test
        void manufacturerDashboardGetOrganization_returnsOrgNameOnlyWhenApproved() {
                ManufacturerDashboardController dashboardController = new ManufacturerDashboardController(
                                userRepository,
                                organizationRepository,
                                manufacturerPackageRepository,
                                chaincodeService,
                                mock(ConsumerScanHistoryRepository.class),
                                mock(ConsumerReportRepository.class));

                User mfgUser = new User();
                mfgUser.setUsername("test_manufacturer");
                mfgUser.setRole(Role.MANUFACTURER);
                Organization org = new Organization();
                org.setOrgName("Test Manufacturer Org");
                org.setOrgType(OrganizationType.MANUFACTURER);
                org.setApprovalStatus(OrganizationStatus.APPROVED);
                org.setOwningUser(mfgUser);

                when(userRepository.findByUsername("test_manufacturer")).thenReturn(Optional.of(mfgUser));
                when(organizationRepository.findByOwningUser(mfgUser)).thenReturn(Optional.of(org));
                SecurityContextHolder.getContext().setAuthentication(
                                new UsernamePasswordAuthenticationToken("test_manufacturer", null, List.of()));

                ResponseEntity<Map<String, String>> resp = dashboardController.getOrganization();
                assertEquals(HttpStatus.OK, resp.getStatusCode());
                assertEquals("Test Manufacturer Org", resp.getBody().get("orgName"));

                org.setApprovalStatus(OrganizationStatus.PENDING_APPROVAL);
                assertThrows(OrganizationNotApprovedException.class, dashboardController::getOrganization);
        }

        @Test
        void testCreatePackage_whenFabricCommitFails_doesNotPersistPostgresRecord() throws Exception {
                User mfgUser = new User();
                mfgUser.setUsername("test_manufacturer");
                mfgUser.setRole(Role.MANUFACTURER);
                mfgUser.setEnabled(true);
                Organization org = new Organization();
                org.setId(101L);
                org.setOrgName("Test Manufacturer Org");
                org.setOrgType(OrganizationType.MANUFACTURER);
                org.setApprovalStatus(OrganizationStatus.APPROVED);
                org.setOwningUser(mfgUser);

                when(userRepository.findByUsername("test_manufacturer")).thenReturn(Optional.of(mfgUser));
                when(organizationRepository.findByOwningUser(mfgUser)).thenReturn(Optional.of(org));
                when(organizationRepository.findByOrgName("Test Manufacturer Org")).thenReturn(List.of(org));
                SecurityContextHolder.getContext().setAuthentication(
                                new UsernamePasswordAuthenticationToken("test_manufacturer", null, List.of()));

                CreatePackageRequest req = new CreatePackageRequest();
                req.setPackageId("PKG-FAIL-CREATE");
                req.setProductId("PROD-1");
                req.setBatchId("BATCH-1");
                req.setManufacturer("Test Manufacturer Org");
                req.setManufacturingDate("2026-11-28");
                req.setExpiryDate("2028-11-28");

                CommitException mvccEx = mock(CommitException.class);
                when(mvccEx.getCode()).thenReturn(TxValidationCode.MVCC_READ_CONFLICT);
                when(mvccEx.getMessage()).thenReturn("Commit of transaction tx-1 failed with status code 10 (MVCC_READ_CONFLICT)");
                when(chaincodeService.createPackage(
                                "PKG-FAIL-CREATE", "PROD-1", "BATCH-1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"))
                                .thenThrow(mvccEx);

                CommitException thrown = assertThrows(CommitException.class, () -> controller.testCreatePackage(req));
                assertEquals(TxValidationCode.MVCC_READ_CONFLICT, thrown.getCode());
                verifyNoInteractions(manufacturerPackageRepository);

                ResponseEntity<Map<String, String>> conflictResp = exceptionHandler.handleCommitException(thrown);
                assertEquals(HttpStatus.CONFLICT, conflictResp.getStatusCode());

                CommitException phantomEx = mock(CommitException.class);
                when(phantomEx.getCode()).thenReturn(TxValidationCode.PHANTOM_READ_CONFLICT);
                when(phantomEx.getMessage()).thenReturn("Commit failed");
                assertEquals(HttpStatus.CONFLICT, exceptionHandler.handleCommitException(phantomEx).getStatusCode());

                CommitException epfEx = mock(CommitException.class);
                when(epfEx.getCode()).thenReturn(TxValidationCode.ENDORSEMENT_POLICY_FAILURE);
                when(epfEx.getMessage()).thenReturn("Commit failed (ENDORSEMENT_POLICY_FAILURE)");
                assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exceptionHandler.handleCommitException(epfEx).getStatusCode());

                // Fabric commit succeeds but PostgreSQL index save fails -> explicit error citing txId
                when(chaincodeService.createPackage(
                                "PKG-DB-FAIL", "PROD-1", "BATCH-1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"))
                                .thenReturn("{\"commitStatus\":\"VALID\",\"transactionId\":\"tx-fabric-99\"}");
                when(manufacturerPackageRepository.save(ArgumentMatchers.any()))
                                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("DB down"));
                CreatePackageRequest failSaveReq = new CreatePackageRequest();
                failSaveReq.setPackageId("PKG-DB-FAIL");
                failSaveReq.setProductId("PROD-1");
                failSaveReq.setBatchId("BATCH-1");
                failSaveReq.setManufacturer("Test Manufacturer Org");
                failSaveReq.setManufacturingDate("2026-11-28");
                failSaveReq.setExpiryDate("2028-11-28");

                IllegalStateException syncEx = assertThrows(IllegalStateException.class,
                                () -> controller.testCreatePackage(failSaveReq));
                assertTrue(syncEx.getMessage().contains("tx-fabric-99"));
        }
}
