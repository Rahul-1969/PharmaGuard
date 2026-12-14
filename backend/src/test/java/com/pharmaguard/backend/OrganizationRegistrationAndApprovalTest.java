package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.OrganizationAdminController;
import com.pharmaguard.backend.controller.OrganizationRegistrationController;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtAuthenticationEntryPoint;
import com.pharmaguard.backend.security.JwtAuthenticationFilter;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.security.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.KeyGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.dao.DataIntegrityViolationException;

@WebMvcTest(controllers = {
        OrganizationRegistrationController.class,
        OrganizationAdminController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        JwtTokenProvider.class,
        ChaincodeExceptionHandler.class
})
class OrganizationRegistrationAndApprovalTest {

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
    private UserRepository userRepository;

    @MockitoBean
    private OrganizationRepository organizationRepository;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(any())).thenReturn("encoded-pass");
        when(organizationRepository.existsByNormalizedOrgName("Test Manufacturer Org")).thenReturn(true);
    }

    @Test
    void registerOrganization_existingApprovedOrgName_returnsConflict() throws Exception {
        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"new_mfg_1\",\"password\":\"Pass123!\",\"email\":\"new1@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"Test Manufacturer Org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict: Organization registration conflict"));

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void registerOrganization_caseOnlyDuplicate_returnsConflict() throws Exception {
        when(organizationRepository.existsByNormalizedOrgName("test manufacturer org")).thenReturn(true);

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"new_mfg_2\",\"password\":\"Pass123!\",\"email\":\"new2@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"test manufacturer org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isConflict());

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void registerOrganization_whitespaceBypassAttempt_trimmedAndRejectedWithConflict() throws Exception {
        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"new_mfg_3\",\"password\":\"Pass123!\",\"email\":\"new3@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"  Test Manufacturer Org  \",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isConflict());

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void registerOrganization_orgNameCollidingWithExistingUsername_returnsConflict() throws Exception {
        when(userRepository.existsByUsernameIgnoreCase("test_manufacturer")).thenReturn(true);

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"brand_new_user\",\"password\":\"Pass123!\",\"email\":\"new4@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"test_manufacturer\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isConflict());

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void registerOrganization_usernameCollidingWithExistingOrgName_returnsConflict() throws Exception {
        when(organizationRepository.existsByNormalizedOrgName("ExistingOrgSlug")).thenReturn(true);

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ExistingOrgSlug\",\"password\":\"Pass123!\",\"email\":\"new5@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"Unique New Org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isConflict());

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void registerOrganization_invalidUsernameEmailOrRoleTypeMismatch_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bad user!\",\"password\":\"Pass123!\",\"email\":\"valid@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"Valid Org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"valid_user\",\"password\":\"Pass123!\",\"email\":\"not-an-email\",\"role\":\"MANUFACTURER\",\"orgName\":\"Valid Org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"valid_user\",\"password\":\"Pass123!\",\"email\":\"valid@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"Valid Org\",\"orgType\":\"DISTRIBUTOR\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"valid_user\",\"password\":\"Pass123!\",\"email\":\"valid@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"\\tTest Manufacturer Org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isBadRequest());

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void registerOrganization_concurrentDbUniqueIndexViolation_returnsConflictWithoutLeakingSqlConstraint() throws Exception {
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(organizationRepository.save(any(Organization.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key violates unique constraint \"uk_organization_org_name_normalized\""));

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"race_user_1\",\"password\":\"Pass123!\",\"email\":\"race1@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"Race Org\",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict: Resource already exists"))
                .andExpect(jsonPath("$.details").value("The request conflicts with an existing registered record"));
    }

    @Test
    void registerOrganization_uniqueTrimmedOrg_createsPendingOrganization() throws Exception {
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(post("/api/public/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"  unique_mfg  \",\"password\":\"Pass123!\",\"email\":\"unique@example.com\",\"role\":\"MANUFACTURER\",\"orgName\":\"  Unique Pharma Inc  \",\"orgType\":\"MANUFACTURER\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("unique_mfg"))
                .andExpect(jsonPath("$.orgName").value("Unique Pharma Inc"))
                .andExpect(jsonPath("$.approvalStatus").value("PENDING_APPROVAL"));
    }

    @Test
    void adminApprovalWorkflow_approveAndSuspend_remainIntact() throws Exception {
        User owner = new User();
        owner.setUsername("pending_user");
        owner.setRole(Role.DISTRIBUTOR);

        Organization org = new Organization();
        org.setId(55L);
        org.setOrgName("Pending Dist LLC");
        org.setOrgType(OrganizationType.DISTRIBUTOR);
        org.setApprovalStatus(OrganizationStatus.PENDING_APPROVAL);
        org.setOwningUser(owner);

        when(organizationRepository.findById(55L)).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(post("/api/admin/organizations/55/approve")
                        .with(user("test_admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        mockMvc.perform(post("/api/admin/organizations/55/suspend")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Audit review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("SUSPENDED"));

        // Non-ADMIN role rejected
        mockMvc.perform(post("/api/admin/organizations/55/approve")
                        .with(user("test_mfg").roles("MANUFACTURER")))
                .andExpect(status().isForbidden());

        // Malformed body rejected with 400
        mockMvc.perform(post("/api/admin/organizations/55/reject")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest());

        // REJECTED -> APPROVED invalid transition blocked with 409
        org.setApprovalStatus(OrganizationStatus.REJECTED);
        mockMvc.perform(post("/api/admin/organizations/55/approve")
                        .with(user("test_admin").roles("ADMIN")))
                .andExpect(status().isConflict());
    }
}
