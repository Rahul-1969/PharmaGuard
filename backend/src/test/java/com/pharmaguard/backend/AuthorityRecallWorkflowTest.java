package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.AuthorityController;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.ReportReason;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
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
import org.hyperledger.fabric.protos.peer.TxValidationCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.KeyGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthorityController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        JwtTokenProvider.class,
        ChaincodeExceptionHandler.class,
        PackageAuthorizationService.class
})
class AuthorityRecallWorkflowTest {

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

    @Autowired
    private PackageAuthorizationService packageAuthorizationService;

    @MockitoBean
    private ConsumerReportRepository consumerReportRepository;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private OrganizationRepository organizationRepository;

    @MockitoBean
    private PharmaGuardChaincodeService chaincodeService;

    @MockitoBean
    private ManufacturerPackageRepository manufacturerPackageRepository;

    private User authorityNoOrg;
    private User authorityApprovedOrg;
    private User authorityPendingOrg;
    private User disabledAuthority;

    @BeforeEach
    void setUp() {
        authorityNoOrg = makeUser(10L, "test_authority", Role.AUTHORITY, true);
        authorityApprovedOrg = makeUser(11L, "auth_org_ok", Role.AUTHORITY, true);
        authorityPendingOrg = makeUser(12L, "auth_org_pending", Role.AUTHORITY, true);
        disabledAuthority = makeUser(13L, "auth_disabled", Role.AUTHORITY, false);

        Organization approvedOrg = makeOrg(201L, "Regulator Approved", OrganizationStatus.APPROVED, authorityApprovedOrg);
        Organization pendingOrg = makeOrg(202L, "Regulator Pending", OrganizationStatus.PENDING_APPROVAL, authorityPendingOrg);

        when(userRepository.findByUsername("test_authority")).thenReturn(Optional.of(authorityNoOrg));
        when(organizationRepository.findByOwningUser(authorityNoOrg)).thenReturn(Optional.empty());

        when(userRepository.findByUsername("auth_org_ok")).thenReturn(Optional.of(authorityApprovedOrg));
        when(organizationRepository.findByOwningUser(authorityApprovedOrg)).thenReturn(Optional.of(approvedOrg));

        when(userRepository.findByUsername("auth_org_pending")).thenReturn(Optional.of(authorityPendingOrg));
        when(organizationRepository.findByOwningUser(authorityPendingOrg)).thenReturn(Optional.of(pendingOrg));

        when(userRepository.findByUsername("auth_disabled")).thenReturn(Optional.of(disabledAuthority));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private User makeUser(Long id, String username, Role role, boolean enabled) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setRole(role);
        u.setEnabled(enabled);
        return u;
    }

    private Organization makeOrg(Long id, String name, OrganizationStatus status, User owner) {
        Organization org = new Organization();
        org.setId(id);
        org.setOrgName(name);
        org.setOrgType(OrganizationType.MANUFACTURER);
        org.setApprovalStatus(status);
        org.setOwningUser(owner);
        return org;
    }

    private String ledgerJson(String packageId, String owner, String state, boolean recallStatus) {
        return String.format(
                "{\"packageId\":\"%s\",\"productId\":\"PRD-1\",\"batchId\":\"BAT-1\",\"manufacturer\":\"Test Manufacturer Org\",\"manufacturingDate\":\"2026-01-01\",\"expiryDate\":\"2029-12-31\",\"currentOwner\":\"%s\",\"currentState\":\"%s\",\"recallStatus\":%s}",
                packageId, owner, state, recallStatus
        );
    }

    @Test
    void authorityRecallAndBlock_downstreamPackage_succeedsWithAtomicPreconditions() throws Exception {
        when(chaincodeService.queryPackage("PKG-AUTH-1"))
                .thenReturn(ledgerJson("PKG-AUTH-1", "Test Distributor Org", "DISPATCHED", false));
        when(chaincodeService.updatePackageState("PKG-AUTH-1", "Test Distributor Org", "DISPATCHED", "RECALLED"))
                .thenReturn("{\"commitStatus\":\"VALID\",\"payload\":\"{\\\"currentState\\\":\\\"RECALLED\\\"}\"}");

        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-1/recall")
                        .with(user("test_authority").roles("AUTHORITY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commitStatus").value("VALID"));

        when(chaincodeService.queryPackage("PKG-AUTH-2"))
                .thenReturn(ledgerJson("PKG-AUTH-2", "Test Pharmacy Org", "AVAILABLE", false));
        when(chaincodeService.updatePackageState("PKG-AUTH-2", "Test Pharmacy Org", "AVAILABLE", "BLOCKED"))
                .thenReturn("{\"commitStatus\":\"VALID\",\"payload\":\"{\\\"currentState\\\":\\\"BLOCKED\\\"}\"}");

        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-2/block")
                        .with(user("auth_org_ok").roles("AUTHORITY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commitStatus").value("VALID"));

        verify(chaincodeService).updatePackageState("PKG-AUTH-1", "Test Distributor Org", "DISPATCHED", "RECALLED");
        verify(chaincodeService).updatePackageState("PKG-AUTH-2", "Test Pharmacy Org", "AVAILABLE", "BLOCKED");
    }

    @Test
    void authorityRecallAndBlock_disabledUserOrUnapprovedOrg_rejectedWithoutSubmitting() throws Exception {
        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-3/recall")
                        .with(user("auth_disabled").roles("AUTHORITY")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-3/block")
                        .with(user("auth_org_pending").roles("AUTHORITY")))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).updatePackageState(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void authorityRecallAndBlock_nonAuthorityRolesAndUnauthenticated_rejected() throws Exception {
        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-4/recall"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-4/recall")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-4/block")
                        .with(user("test_admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/authority/packages/PKG-AUTH-4/recall")
                        .with(user("consumer@example.com").roles("CONSUMER")))
                .andExpect(status().isForbidden());

        verify(chaincodeService, never()).updatePackageState(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void authorityRecallAndBlock_terminalPackages_rejectedAndPreconditionConflictsMapTo409() throws Exception {
        when(chaincodeService.queryPackage("PKG-TERM-1"))
                .thenReturn(ledgerJson("PKG-TERM-1", "Test Pharmacy Org", "RECALLED", true));
        mockMvc.perform(post("/api/authority/packages/PKG-TERM-1/block")
                        .with(user("test_authority").roles("AUTHORITY")))
                .andExpect(status().isBadRequest());

        when(chaincodeService.queryPackage("PKG-RACE-AUTH"))
                .thenReturn(ledgerJson("PKG-RACE-AUTH", "Test Distributor Org", "DISPATCHED", false));
        EndorseException staleOwnerEx = mock(EndorseException.class);
        when(staleOwnerEx.getDetails()).thenReturn(List.of(
                ErrorDetail.newBuilder().setMessage("STALE_OWNER_PRECONDITION mismatch").build()
        ));
        when(staleOwnerEx.getMessage()).thenReturn("Endorsement failed");
        when(chaincodeService.updatePackageState("PKG-RACE-AUTH", "Test Distributor Org", "DISPATCHED", "RECALLED"))
                .thenThrow(staleOwnerEx);

        mockMvc.perform(post("/api/authority/packages/PKG-RACE-AUTH/recall")
                        .with(user("test_authority").roles("AUTHORITY")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict: Stale package precondition"));

        CommitException mvccEx = mock(CommitException.class);
        when(mvccEx.getCode()).thenReturn(TxValidationCode.MVCC_READ_CONFLICT);
        when(mvccEx.getMessage()).thenReturn("MVCC commit failure");
        when(chaincodeService.updatePackageState("PKG-RACE-AUTH", "Test Distributor Org", "DISPATCHED", "BLOCKED"))
                .thenThrow(mvccEx);

        mockMvc.perform(post("/api/authority/packages/PKG-RACE-AUTH/block")
                        .with(user("test_authority").roles("AUTHORITY")))
                .andExpect(status().isConflict());
    }

    @Test
    void authorityComplianceService_doesNotAllowGeneralStateOverrides() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("test_authority", null, List.of())
        );

        assertThrows(AccessDeniedException.class, () ->
                packageAuthorizationService.authorizeAuthorityComplianceUpdate("PKG-ANY", "AVAILABLE"));
        assertThrows(AccessDeniedException.class, () ->
                packageAuthorizationService.authorizeAuthorityComplianceUpdate("PKG-ANY", "EXPIRED"));
        assertThrows(AccessDeniedException.class, () ->
                packageAuthorizationService.authorizeAuthorityComplianceUpdate("PKG-ANY", "DISPATCHED"));
    }

    @Test
    void authorityReviewNotes_validatesInputEnabledUserAndPopulatesReviewedBy() throws Exception {
        ConsumerReport escalated = new ConsumerReport();
        escalated.setId(42L);
        escalated.setPackageId("PKG-ESC-1");
        escalated.setReason(ReportReason.SUSPECTED_COUNTERFEIT);
        escalated.setStatus(ReportStatus.ESCALATED_TO_AUTHORITY);
        escalated.setCreatedAt(java.time.LocalDateTime.now());
        escalated.setUpdatedAt(java.time.LocalDateTime.now());

        when(consumerReportRepository.findById(42L)).thenReturn(Optional.of(escalated));
        when(consumerReportRepository.save(escalated)).thenReturn(escalated);

        mockMvc.perform(patch("/api/authority/reports/42/notes")
                        .with(user("test_authority").roles("AUTHORITY"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Verified batch recall required\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewedBy").value(10))
                .andExpect(jsonPath("$.reviewNotes").value("Verified batch recall required"));

        // Disabled authority blocked
        mockMvc.perform(patch("/api/authority/reports/42/notes")
                        .with(user("auth_disabled").roles("AUTHORITY"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Should fail\"}"))
                .andExpect(status().isForbidden());

        // Missing body / null reviewNotes rejected
        mockMvc.perform(patch("/api/authority/reports/42/notes")
                        .with(user("test_authority").roles("AUTHORITY"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Non-escalated report rejected
        escalated.setStatus(ReportStatus.SUBMITTED);
        mockMvc.perform(patch("/api/authority/reports/42/notes")
                        .with(user("test_authority").roles("AUTHORITY"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Not escalated\"}"))
                .andExpect(status().isForbidden());
    }
}
