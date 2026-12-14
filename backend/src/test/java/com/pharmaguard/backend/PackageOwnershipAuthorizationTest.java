package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.ChaincodeTestController;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.ManufacturerPackageRepository;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtAuthenticationEntryPoint;
import com.pharmaguard.backend.security.JwtAuthenticationFilter;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.security.SecurityConfig;
import com.pharmaguard.backend.service.PackageAuthorizationService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.EndorseException;
import org.hyperledger.fabric.protos.gateway.ErrorDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.KeyGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChaincodeTestController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        JwtTokenProvider.class,
        ChaincodeExceptionHandler.class,
        PackageAuthorizationService.class
})
class PackageOwnershipAuthorizationTest {

    @DynamicPropertySource
    static void jwtProps(DynamicPropertyRegistry registry) throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("HmacSHA256");
        keyGen.init(256);
        String secret = Base64.getEncoder().encodeToString(keyGen.generateKey().getEncoded());
        registry.add("jwt.secret", () -> secret);
        registry.add("jwt.expiration-ms", () -> "3600000");
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PharmaGuardChaincodeService chaincodeService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private OrganizationRepository organizationRepository;

    @MockitoBean
    private ManufacturerPackageRepository manufacturerPackageRepository;

    private User mfgUser;
    private Organization mfgOrg;
    private User distUser;
    private Organization distOrg;
    private User wholeUser;
    private Organization wholeOrg;
    private User pharmUser;
    private Organization pharmOrg;
    private User pendingOrgUser;
    private Organization pendingOrg;
    private User adminUser;
    private User authorityUser;

    @BeforeEach
    void setUp() {
        mfgUser = makeUser(1L, "test_manufacturer", Role.MANUFACTURER);
        mfgOrg = makeOrg(101L, "Test Manufacturer Org", OrganizationType.MANUFACTURER, OrganizationStatus.APPROVED, mfgUser);

        distUser = makeUser(2L, "test_distributor", Role.DISTRIBUTOR);
        distOrg = makeOrg(102L, "Test Distributor Org", OrganizationType.DISTRIBUTOR, OrganizationStatus.APPROVED, distUser);

        wholeUser = makeUser(3L, "test_wholesaler", Role.WHOLESALER);
        wholeOrg = makeOrg(103L, "Test Wholesaler Org", OrganizationType.WHOLESALER, OrganizationStatus.APPROVED, wholeUser);

        pharmUser = makeUser(4L, "test_pharmacy", Role.PHARMACY);
        pharmOrg = makeOrg(104L, "Test Pharmacy Org", OrganizationType.PHARMACY, OrganizationStatus.APPROVED, pharmUser);

        pendingOrgUser = makeUser(5L, "pending_distributor", Role.DISTRIBUTOR);
        pendingOrg = makeOrg(105L, "Pending Distributor Org", OrganizationType.DISTRIBUTOR, OrganizationStatus.PENDING_APPROVAL, pendingOrgUser);

        adminUser = makeUser(6L, "test_admin", Role.ADMIN);
        authorityUser = makeUser(7L, "test_authority", Role.AUTHORITY);

        registerActor(mfgUser, mfgOrg);
        registerActor(distUser, distOrg);
        registerActor(wholeUser, wholeOrg);
        registerActor(pharmUser, pharmOrg);
        registerActor(pendingOrgUser, pendingOrg);

        when(userRepository.findByUsername("test_admin")).thenReturn(Optional.of(adminUser));
        when(userRepository.findByUsername("test_authority")).thenReturn(Optional.of(authorityUser));
    }

    private User makeUser(Long id, String username, Role role) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setRole(role);
        u.setEnabled(true);
        return u;
    }

    private Organization makeOrg(Long id, String orgName, OrganizationType orgType, OrganizationStatus status, User owner) {
        Organization org = new Organization();
        org.setId(id);
        org.setOrgName(orgName);
        org.setOrgType(orgType);
        org.setApprovalStatus(status);
        org.setOwningUser(owner);
        return org;
    }

    private void registerActor(User user, Organization org) {
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        when(organizationRepository.findByOwningUser(user)).thenReturn(Optional.of(org));
        when(organizationRepository.findByOrgName(org.getOrgName())).thenReturn(List.of(org));
    }

    private String ledgerJson(String packageId, String owner, String state, boolean recallStatus) {
        return String.format(
                "{\"packageId\":\"%s\",\"productId\":\"PRD-1\",\"batchId\":\"BAT-1\",\"manufacturer\":\"Test Manufacturer Org\",\"manufacturingDate\":\"2026-01-01\",\"expiryDate\":\"2029-12-31\",\"currentOwner\":\"%s\",\"currentState\":\"%s\",\"recallStatus\":%s}",
                packageId, owner, state, recallStatus
        );
    }

    // --- Package Creation Tests ---

    @Test
    void createPackage_ownManufacturerOrg_succeeds() throws Exception {
        when(chaincodeService.createPackage("PKG-100", "PRD-1", "BAT-1", "Test Manufacturer Org", "2026-01-01", "2029-12-31"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-create")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageId\":\"PKG-100\",\"productId\":\"PRD-1\",\"batchId\":\"BAT-1\",\"manufacturer\":\"Test Manufacturer Org\",\"manufacturingDate\":\"2026-01-01\",\"expiryDate\":\"2029-12-31\"}"))
                .andExpect(status().isOk());

        verify(chaincodeService).createPackage("PKG-100", "PRD-1", "BAT-1", "Test Manufacturer Org", "2026-01-01", "2029-12-31");
        verify(manufacturerPackageRepository).save(any());
    }

    @Test
    void createPackage_claimingAnotherOrganizationOrNonManufacturerRole_isRejectedWithoutSubmitting() throws Exception {
        Organization otherMfgOrg = makeOrg(109L, "Other Pharma Org", OrganizationType.MANUFACTURER, OrganizationStatus.APPROVED, makeUser(9L, "other_mfg", Role.MANUFACTURER));
        when(organizationRepository.findByOrgName("Other Pharma Org")).thenReturn(List.of(otherMfgOrg));

        mockMvc.perform(post("/api/chaincode/test-create")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageId\":\"PKG-101\",\"productId\":\"PRD-1\",\"batchId\":\"BAT-1\",\"manufacturer\":\"Other Pharma Org\",\"manufacturingDate\":\"2026-01-01\",\"expiryDate\":\"2029-12-31\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/chaincode/test-create")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageId\":\"PKG-102\",\"productId\":\"PRD-1\",\"batchId\":\"BAT-1\",\"manufacturer\":\"Test Manufacturer Org\",\"manufacturingDate\":\"2026-01-01\",\"expiryDate\":\"2029-12-31\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).createPackage(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    // --- Transfer Ownership Authorization Tests ---

    @Test
    void transferPackage_manufacturerTransferringOwnPackageToApprovedDistributor_succeeds() throws Exception {
        when(chaincodeService.queryPackage("PKG-OWN-1"))
                .thenReturn(ledgerJson("PKG-OWN-1", "Test Manufacturer Org", "MANUFACTURED", false));
        when(chaincodeService.transferPackage("PKG-OWN-1", "Test Manufacturer Org", "Test Distributor Org"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-OWN-1")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isOk());

        verify(chaincodeService).transferPackage("PKG-OWN-1", "Test Manufacturer Org", "Test Distributor Org");
    }

    @Test
    void transferPackage_distributorAttemptingToTransferManufacturersPackage_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-M1"))
                .thenReturn(ledgerJson("PKG-M1", "Test Manufacturer Org", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-M1")
                        .with(user("test_distributor").roles("DISTRIBUTOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Test Wholesaler Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_wholesalerAttemptingToTransferUnrelatedPackage_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-D1"))
                .thenReturn(ledgerJson("PKG-D1", "Test Distributor Org", "DISPATCHED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-D1")
                        .with(user("test_wholesaler").roles("WHOLESALER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Distributor Org\",\"newOwner\":\"Test Pharmacy Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_pharmacyAttemptingToTransferUnrelatedPackage_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-W1"))
                .thenReturn(ledgerJson("PKG-W1", "Test Wholesaler Org", "RECEIVED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-W1")
                        .with(user("test_pharmacy").roles("PHARMACY"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Wholesaler Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_incorrectClientSuppliedCurrentOwner_rejectedWithConflictBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-M2"))
                .thenReturn(ledgerJson("PKG-M2", "Test Manufacturer Org", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-M2")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Wrong Client Claim\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isConflict());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_unknownLegacyOwnerString_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-LEG-UNK"))
                .thenReturn(ledgerJson("PKG-LEG-UNK", "Manufacturer A", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-LEG-UNK")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Manufacturer A\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden: Unmapped ledger currentOwner 'Manufacturer A': does not match any registered organization"));

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_uniqueLegacyUsernameOwner_resolvesDeterministicallyForOwningOrg() throws Exception {
        when(chaincodeService.queryPackage("PKG-LEG-USER"))
                .thenReturn(ledgerJson("PKG-LEG-USER", "test_manufacturer", "MANUFACTURED", false));
        when(chaincodeService.transferPackage("PKG-LEG-USER", "test_manufacturer", "Test Distributor Org"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-LEG-USER")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"test_manufacturer\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isOk());

        verify(chaincodeService).transferPackage("PKG-LEG-USER", "test_manufacturer", "Test Distributor Org");
    }

    @Test
    void transferPackage_ambiguousOwnerMapping_rejectedBeforeSubmit() throws Exception {
        Organization duplicateOrg = makeOrg(199L, "Duplicate Name Org", OrganizationType.MANUFACTURER, OrganizationStatus.APPROVED, makeUser(19L, "dup_owner", Role.MANUFACTURER));
        when(organizationRepository.findByOrgName("Duplicate Name Org")).thenReturn(List.of(mfgOrg, duplicateOrg));
        when(chaincodeService.queryPackage("PKG-AMB"))
                .thenReturn(ledgerJson("PKG-AMB", "Duplicate Name Org", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-AMB")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Duplicate Name Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_unapprovedDestinationOrganization_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-DEST-PEND"))
                .thenReturn(ledgerJson("PKG-DEST-PEND", "Test Manufacturer Org", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-DEST-PEND")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Pending Distributor Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_adminAndAuthority_haveNoTransferPrivilege() throws Exception {
        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-1")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-1")
                        .with(user("test_authority").roles("AUTHORITY"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void transferPackage_backwardSupplyChainHopWhileAvailable_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-BACK"))
                .thenReturn(ledgerJson("PKG-BACK", "Test Pharmacy Org", "AVAILABLE", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-BACK")
                        .with(user("test_pharmacy").roles("PHARMACY"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Pharmacy Org\",\"newOwner\":\"Test Manufacturer Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    // --- State Update Authorization Tests ---

    @Test
    void updatePackageState_unrelatedOrganization_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-ST-1"))
                .thenReturn(ledgerJson("PKG-ST-1", "Test Manufacturer Org", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-update/PKG-ST-1")
                        .param("newState", "DISPATCHED")
                        .with(user("test_distributor").roles("DISTRIBUTOR")))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).updatePackageState(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void updatePackageState_ordinarySupplyChainUserAttemptingRecallOrBlock_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-ST-2"))
                .thenReturn(ledgerJson("PKG-ST-2", "Test Distributor Org", "DISPATCHED", false));

        mockMvc.perform(post("/api/chaincode/test-update/PKG-ST-2")
                        .param("newState", "RECALLED")
                        .with(user("test_distributor").roles("DISTRIBUTOR")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/chaincode/test-update/PKG-ST-2")
                        .param("newState", "BLOCKED")
                        .with(user("test_distributor").roles("DISTRIBUTOR")))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).updatePackageState(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void updatePackageState_unauthorizedReturnedToAvailable_rejectedBeforeSubmit() throws Exception {
        when(chaincodeService.queryPackage("PKG-RET-1"))
                .thenReturn(ledgerJson("PKG-RET-1", "Test Pharmacy Org", "RETURNED", false));

        mockMvc.perform(post("/api/chaincode/test-update/PKG-RET-1")
                        .param("newState", "AVAILABLE")
                        .with(user("test_pharmacy").roles("PHARMACY")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/chaincode/test-update/PKG-RET-1")
                        .param("newState", "AVAILABLE")
                        .with(user("test_admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/chaincode/test-update/PKG-RET-1")
                        .param("newState", "AVAILABLE")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).updatePackageState(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void updatePackageState_validWorkflowTransitionsAndAuthorizedRecallAndBlock_succeed() throws Exception {
        when(chaincodeService.queryPackage("PKG-WF-1"))
                .thenReturn(ledgerJson("PKG-WF-1", "Test Manufacturer Org", "REGISTERED", false));
        when(chaincodeService.updatePackageState("PKG-WF-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-WF-1")
                        .param("newState", "MANUFACTURED")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isOk());

        when(chaincodeService.queryPackage("PKG-WF-D1"))
                .thenReturn(ledgerJson("PKG-WF-D1", "Test Distributor Org", "MANUFACTURED", false));
        when(chaincodeService.updatePackageState("PKG-WF-D1", "Test Distributor Org", "MANUFACTURED", "DISPATCHED"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-WF-D1")
                        .param("newState", "DISPATCHED")
                        .with(user("test_distributor").roles("DISTRIBUTOR")))
                .andExpect(status().isOk());

        when(chaincodeService.queryPackage("PKG-WF-W1"))
                .thenReturn(ledgerJson("PKG-WF-W1", "Test Wholesaler Org", "DISPATCHED", false));
        when(chaincodeService.updatePackageState("PKG-WF-W1", "Test Wholesaler Org", "DISPATCHED", "RECEIVED"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-WF-W1")
                        .param("newState", "RECEIVED")
                        .with(user("test_wholesaler").roles("WHOLESALER")))
                .andExpect(status().isOk());

        when(chaincodeService.queryPackage("PKG-WF-2"))
                .thenReturn(ledgerJson("PKG-WF-2", "Test Pharmacy Org", "RECEIVED", false));
        when(chaincodeService.updatePackageState("PKG-WF-2", "Test Pharmacy Org", "RECEIVED", "AVAILABLE"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-WF-2")
                        .param("newState", "AVAILABLE")
                        .with(user("test_pharmacy").roles("PHARMACY")))
                .andExpect(status().isOk());

        when(chaincodeService.queryPackage("PKG-WF-3"))
                .thenReturn(ledgerJson("PKG-WF-3", "Test Manufacturer Org", "MANUFACTURED", false));
        when(chaincodeService.updatePackageState("PKG-WF-3", "Test Manufacturer Org", "MANUFACTURED", "RECALLED"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-WF-3")
                        .param("newState", "RECALLED")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isOk());

        when(chaincodeService.queryPackage("PKG-WF-4"))
                .thenReturn(ledgerJson("PKG-WF-4", "Test Distributor Org", "DISPATCHED", false));
        when(chaincodeService.updatePackageState("PKG-WF-4", "Test Distributor Org", "DISPATCHED", "BLOCKED"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-WF-4")
                        .param("newState", "BLOCKED")
                        .with(user("test_admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(chaincodeService).updatePackageState("PKG-WF-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED");
        verify(chaincodeService).updatePackageState("PKG-WF-D1", "Test Distributor Org", "MANUFACTURED", "DISPATCHED");
        verify(chaincodeService).updatePackageState("PKG-WF-W1", "Test Wholesaler Org", "DISPATCHED", "RECEIVED");
        verify(chaincodeService).updatePackageState("PKG-WF-2", "Test Pharmacy Org", "RECEIVED", "AVAILABLE");
        verify(chaincodeService).updatePackageState("PKG-WF-3", "Test Manufacturer Org", "MANUFACTURED", "RECALLED");
        verify(chaincodeService).updatePackageState("PKG-WF-4", "Test Distributor Org", "DISPATCHED", "BLOCKED");
    }

    @Test
    void nonApprovedDuplicatesAndUsernameNamespaceShadowing_doNotBlockLegitimateApprovedOrg() throws Exception {
        Organization pendingDup = makeOrg(150L, "Test Manufacturer Org", OrganizationType.MANUFACTURER, OrganizationStatus.PENDING_APPROVAL, makeUser(50L, "pending_dup", Role.MANUFACTURER));
        Organization rejectedDup = makeOrg(151L, "Test Manufacturer Org", OrganizationType.MANUFACTURER, OrganizationStatus.REJECTED, makeUser(51L, "rej_dup", Role.MANUFACTURER));
        Organization suspendedUserCollision = makeOrg(152L, "Suspended Unrelated", OrganizationType.MANUFACTURER, OrganizationStatus.SUSPENDED, makeUser(52L, "Test Manufacturer Org", Role.MANUFACTURER));

        when(organizationRepository.findByOrgName("Test Manufacturer Org")).thenReturn(List.of(mfgOrg, pendingDup, rejectedDup));
        when(userRepository.findByUsername("Test Manufacturer Org")).thenReturn(Optional.of(suspendedUserCollision.getOwningUser()));
        when(organizationRepository.findByOwningUser(suspendedUserCollision.getOwningUser())).thenReturn(Optional.of(suspendedUserCollision));

        when(chaincodeService.queryPackage("PKG-DOS-RES"))
                .thenReturn(ledgerJson("PKG-DOS-RES", "Test Manufacturer Org", "MANUFACTURED", false));
        when(chaincodeService.transferPackage("PKG-DOS-RES", "Test Manufacturer Org", "Test Distributor Org"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-DOS-RES")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isOk());

        verify(chaincodeService).transferPackage("PKG-DOS-RES", "Test Manufacturer Org", "Test Distributor Org");
    }

    @Test
    void approvedOrgNameVsApprovedUsernameCollision_remainsAmbiguousAndRejected() throws Exception {
        Organization approvedOther = makeOrg(160L, "Different Name Org", OrganizationType.DISTRIBUTOR, OrganizationStatus.APPROVED, makeUser(60L, "Test Manufacturer Org", Role.DISTRIBUTOR));
        when(userRepository.findByUsername("Test Manufacturer Org")).thenReturn(Optional.of(approvedOther.getOwningUser()));
        when(organizationRepository.findByOwningUser(approvedOther.getOwningUser())).thenReturn(Optional.of(approvedOther));
        when(chaincodeService.queryPackage("PKG-NS-AMB"))
                .thenReturn(ledgerJson("PKG-NS-AMB", "Test Manufacturer Org", "MANUFACTURED", false));

        mockMvc.perform(post("/api/chaincode/test-transfer/PKG-NS-AMB")
                        .with(user("test_manufacturer").roles("MANUFACTURER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentOwner\":\"Test Manufacturer Org\",\"newOwner\":\"Test Distributor Org\"}"))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).transferPackage(anyString(), anyString(), anyString());
    }

    @Test
    void updatePackageState_staleOwnerOrStaleStateOrMvccConflict_mapsToHttp409() throws Exception {
        when(chaincodeService.queryPackage("PKG-RACE-1"))
                .thenReturn(ledgerJson("PKG-RACE-1", "Test Manufacturer Org", "REGISTERED", false));

        EndorseException staleOwnerEx = org.mockito.Mockito.mock(EndorseException.class);
        ErrorDetail ownerDetail = ErrorDetail.newBuilder()
                .setMessage("STALE_OWNER_PRECONDITION State update rejected: stale owner precondition mismatch")
                .build();
        when(staleOwnerEx.getDetails()).thenReturn(List.of(ownerDetail));
        when(staleOwnerEx.getMessage()).thenReturn("Endorsement failed");
        when(chaincodeService.updatePackageState("PKG-RACE-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"))
                .thenThrow(staleOwnerEx);

        mockMvc.perform(post("/api/chaincode/test-update/PKG-RACE-1")
                        .param("newState", "MANUFACTURED")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict: Stale package precondition"));

        EndorseException staleStateEx = org.mockito.Mockito.mock(EndorseException.class);
        ErrorDetail stateDetail = ErrorDetail.newBuilder()
                .setMessage("STALE_STATE_PRECONDITION State update rejected: stale state precondition mismatch")
                .build();
        when(staleStateEx.getDetails()).thenReturn(List.of(stateDetail));
        when(staleStateEx.getMessage()).thenReturn("Endorsement failed");
        when(chaincodeService.updatePackageState("PKG-RACE-1", "Test Manufacturer Org", "REGISTERED", "RECALLED"))
                .thenThrow(staleStateEx);

        mockMvc.perform(post("/api/chaincode/test-update/PKG-RACE-1")
                        .param("newState", "RECALLED")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict: Stale package precondition"));

        CommitException mvccEx = org.mockito.Mockito.mock(CommitException.class);
        when(mvccEx.getMessage()).thenReturn("Transaction failed with MVCC_READ_CONFLICT");
        when(chaincodeService.updatePackageState("PKG-RACE-1", "Test Manufacturer Org", "REGISTERED", "EXPIRED"))
                .thenThrow(mvccEx);

        mockMvc.perform(post("/api/chaincode/test-update/PKG-RACE-1")
                        .param("newState", "EXPIRED")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict: Concurrent ledger modification detected"));
    }

    @Test
    void updatePackageState_legacyUsernameOwner_passesLedgerOwnerAndStateToChaincode() throws Exception {
        when(chaincodeService.queryPackage("PKG-LEG-ST"))
                .thenReturn(ledgerJson("PKG-LEG-ST", "test_manufacturer", "REGISTERED", false));
        when(chaincodeService.updatePackageState("PKG-LEG-ST", "test_manufacturer", "REGISTERED", "MANUFACTURED"))
                .thenReturn("{\"commitStatus\":\"VALID\"}");

        mockMvc.perform(post("/api/chaincode/test-update/PKG-LEG-ST")
                        .param("newState", "MANUFACTURED")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isOk());

        verify(chaincodeService).updatePackageState("PKG-LEG-ST", "test_manufacturer", "REGISTERED", "MANUFACTURED");
    }

    // --- Fix A3 Part 1 Regression Preservation Check ---

    @Test
    void queryAndVerifyEndpoints_preserveFixA3AuthorizationRules() throws Exception {
        when(chaincodeService.queryPackage("PKG-Q1"))
                .thenReturn(ledgerJson("PKG-Q1", "Test Manufacturer Org", "REGISTERED", false));

        mockMvc.perform(get("/api/chaincode/test-query/PKG-Q1")
                        .with(user("consumer@example.com").roles("CONSUMER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/chaincode/test-query/PKG-Q1")
                        .with(user("test_authority").roles("AUTHORITY")))
                .andExpect(status().isOk());
    }

    @Test
    void verifyEndpoint_derivesSupplyChainOrganizationAndRejectsSpoofing() throws Exception {
        when(chaincodeService.verifyPackage("PKG-VER-1", "Test Distributor Org"))
                .thenReturn("{\"packageId\":\"PKG-VER-1\",\"provenanceStatus\":\"VERIFIED\"}");

        // Spoofing another org in verifyingParty is rejected
        mockMvc.perform(get("/api/chaincode/test-verify/PKG-VER-1")
                        .param("verifyingParty", "Test Manufacturer Org")
                        .with(user("test_distributor").roles("DISTRIBUTOR")))
                .andExpect(status().isForbidden());

        // Omitted verifyingParty derives caller's approved organization from DB
        mockMvc.perform(get("/api/chaincode/test-verify/PKG-VER-1")
                        .with(user("test_distributor").roles("DISTRIBUTOR")))
                .andExpect(status().isOk());
        verify(chaincodeService).verifyPackage("PKG-VER-1", "Test Distributor Org");
    }
}
