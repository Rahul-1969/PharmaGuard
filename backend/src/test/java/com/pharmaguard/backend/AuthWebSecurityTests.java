package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.AdminController;
import com.pharmaguard.backend.controller.AuthController;
import com.pharmaguard.backend.controller.AuthorityController;
import com.pharmaguard.backend.controller.ConsumerAuthController;
import com.pharmaguard.backend.controller.ManufacturerDashboardController;
import com.pharmaguard.backend.dto.LoginResponse;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.exception.InvalidCredentialsException;
import com.pharmaguard.backend.exception.InvalidOtpException;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
import com.pharmaguard.backend.repository.ConsumerScanHistoryRepository;
import com.pharmaguard.backend.repository.ManufacturerPackageRepository;
import com.pharmaguard.backend.repository.OrganizationRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtAuthenticationEntryPoint;
import com.pharmaguard.backend.security.JwtAuthenticationFilter;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.security.SecurityConfig;
import com.pharmaguard.backend.service.AuthService;
import com.pharmaguard.backend.service.OtpService;
import com.pharmaguard.backend.service.PackageAuthorizationService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import com.pharmaguard.backend.service.UserAdminService;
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
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        AuthController.class,
        ConsumerAuthController.class,
        ManufacturerDashboardController.class,
        AuthorityController.class,
        AdminController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        JwtTokenProvider.class,
        ChaincodeExceptionHandler.class
})
class AuthWebSecurityTests {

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
    private AuthService authService;

    @MockitoBean
    private OtpService otpService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private OrganizationRepository organizationRepository;

    @MockitoBean
    private ManufacturerPackageRepository manufacturerPackageRepository;

    @MockitoBean
    private PharmaGuardChaincodeService chaincodeService;

    @MockitoBean
    private PackageAuthorizationService packageAuthorizationService;

    @MockitoBean
    private ConsumerScanHistoryRepository consumerScanHistoryRepository;

    @MockitoBean
    private ConsumerReportRepository consumerReportRepository;

    @MockitoBean
    private UserAdminService userAdminService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void authLogin_validAndInvalidCredentials_returnExpectedStatuses() throws Exception {
        doNothing().when(authService).authenticateAndSendOtp(any());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_manufacturer\",\"password\":\"pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpRequired").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());

        doThrow(new InvalidCredentialsException("Invalid username or password"))
                .when(authService).authenticateAndSendOtp(any());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_manufacturer\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("Invalid username or password"));
    }

    @Test
    void verify2fa_validInvalidExpiredAndMissingOtp_returnExpectedStatuses() throws Exception {
        when(authService.completeLogin(any()))
                .thenReturn(new LoginResponse(1L, "test_admin", Role.ADMIN, "jwt.token.val"));

        mockMvc.perform(post("/api/auth/verify-2fa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_admin\",\"otp\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.username").value("test_admin"))
                .andExpect(jsonPath("$.token").value("jwt.token.val"));

        doThrow(new InvalidOtpException("Invalid OTP")).when(authService).completeLogin(any());
        mockMvc.perform(post("/api/auth/verify-2fa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_admin\",\"otp\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.details").value("Invalid OTP"));

        doThrow(new InvalidOtpException("Invalid or expired OTP")).when(authService).completeLogin(any());
        mockMvc.perform(post("/api/auth/verify-2fa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_admin\",\"otp\":\"123456\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.details").value("Invalid or expired OTP"));

        // Missing/blank OTP rejected by @NotBlank validation
        mockMvc.perform(post("/api/auth/verify-2fa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_admin\",\"otp\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void consumerAuthEndpoints_missingAndInvalidOtp_rejectedProperly() throws Exception {
        mockMvc.perform(post("/api/public/auth/consumer/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"consumer@example.com\",\"otp\":\"\"}"))
                .andExpect(status().isBadRequest());

        doThrow(new InvalidOtpException("Invalid or expired OTP"))
                .when(otpService).verifyOtp(eq("consumer@example.com"), any(), eq("000000"));

        mockMvc.perform(post("/api/public/auth/consumer/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"consumer@example.com\",\"otp\":\"000000\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void roleAccessControls_blockUnauthorizedRolesAndAnonymousUsers() throws Exception {
        mockMvc.perform(get("/api/authority/reports"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/manufacturer/packages").with(user("consumer").roles("CONSUMER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/authority/reports").with(user("mfg").roles("MANUFACTURER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/users").with(user("auth").roles("AUTHORITY")))
                .andExpect(status().isForbidden());

        when(consumerReportRepository.findByStatus(any())).thenReturn(Collections.emptyList());
        mockMvc.perform(get("/api/authority/reports").with(user("auth").roles("AUTHORITY")))
                .andExpect(status().isOk());

        when(userAdminService.listUsers()).thenReturn(Collections.emptyList());
        mockMvc.perform(get("/api/admin/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
    }
}
