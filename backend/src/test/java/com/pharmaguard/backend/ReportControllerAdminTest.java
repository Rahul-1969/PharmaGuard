package com.pharmaguard.backend;

import com.pharmaguard.backend.config.FileStorageConfig;
import com.pharmaguard.backend.controller.ReportController;
import com.pharmaguard.backend.dto.ManufacturerReportResponse;
import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.ReportReason;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtAuthenticationEntryPoint;
import com.pharmaguard.backend.security.JwtAuthenticationFilter;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.security.SecurityConfig;
import com.pharmaguard.backend.service.ConsumerReportService;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import com.pharmaguard.backend.service.UserAdminService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.KeyGenerator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ReportController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        JwtTokenProvider.class,
        ChaincodeExceptionHandler.class
})
class ReportControllerAdminTest {

    @DynamicPropertySource
    static void jwtProps(DynamicPropertyRegistry registry) throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("HmacSHA256");
        keyGen.init(256);
        String secret = Base64.getEncoder().encodeToString(keyGen.generateKey().getEncoded());
        registry.add("jwt.secret", () -> secret);
        registry.add("jwt.expiration-ms", () -> "3600000");
        registry.add("app.cors.allowed-origins", () -> "https://app.pharmaguard.example");
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsumerReportService reportService;

    @MockitoBean
    private UserRepository userRepository;

    @TempDir
    Path tempDir;

    @Test
    void updateReportStatus_acceptsEscalatedAndValidBackendStatusesRejectsLegacyValues() throws Exception {
        User admin = new User();
        admin.setId(77L);
        admin.setUsername("test_admin");
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        when(userRepository.findByUsername("test_admin")).thenReturn(Optional.of(admin));

        ReportResponse escalated = new ReportResponse();
        escalated.setId(10L);
        escalated.setPackageId("PKG-1");
        escalated.setReason(ReportReason.SUSPECTED_COUNTERFEIT);
        escalated.setDescription("tampered");
        escalated.setStatus(ReportStatus.ESCALATED_TO_AUTHORITY);
        escalated.setCreatedAt(LocalDateTime.now());
        escalated.setUpdatedAt(LocalDateTime.now());
        escalated.setHasPhoto(true);
        escalated.setReviewedBy(77L);
        escalated.setReviewNotes("Escalating");
        when(reportService.updateReportStatus(eq(10L), eq(ReportStatus.ESCALATED_TO_AUTHORITY), eq("Escalating"), eq(77L)))
                .thenReturn(escalated);

        mockMvc.perform(patch("/api/admin/reports/10/status")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ESCALATED_TO_AUTHORITY\",\"reviewNotes\":\"Escalating\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ESCALATED_TO_AUTHORITY"))
                .andExpect(jsonPath("$.reviewedBy").value(77));

        mockMvc.perform(patch("/api/admin/reports/10/status")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PENDING_REVIEW\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReportPhoto_requiresAdminRoleAndStreamsAuthenticatedBytes() throws Exception {
        User admin = new User();
        admin.setId(77L);
        admin.setUsername("test_admin");
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        when(userRepository.findByUsername("test_admin")).thenReturn(Optional.of(admin));

        Path pngFile = tempDir.resolve("evidence.png");
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        Files.write(pngFile, pngBytes);
        when(reportService.getReportPhotoPath(10L)).thenReturn(pngFile);

        mockMvc.perform(get("/api/admin/reports/10/photo"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/reports/10/photo")
                        .with(user("test_manufacturer").roles("MANUFACTURER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/reports/10/photo")
                        .with(user("test_admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(pngBytes));
    }

    @Test
    void submitReport_ignoresSpoofedForwardedForUnlessFromTrustedProxy() throws Exception {
        ReportResponse created = new ReportResponse();
        created.setId(1L);
        created.setPackageId("PKG-REP-1");
        created.setStatus(ReportStatus.SUBMITTED);
        when(reportService.createReport(eq("PKG-REP-1"), eq("OTHER"), any(), any(), any(), eq("203.0.113.5")))
                .thenReturn(created);

        // Direct client spoofing X-Forwarded-For must not be trusted
        mockMvc.perform(multipart("/api/public/reports")
                        .param("packageId", "PKG-REP-1")
                        .param("reason", "OTHER")
                        .header("X-Forwarded-For", "198.51.100.77")
                        .with(req -> {
                            req.setRemoteAddr("203.0.113.5");
                            return req;
                        }))
                .andExpect(status().isCreated());
        verify(reportService).createReport(eq("PKG-REP-1"), eq("OTHER"), any(), any(), any(), eq("203.0.113.5"));

        // Direct unit tests for trusted proxy, malformed headers, and multi-hop XFF
        ReportController trustedController = new ReportController(reportService, userRepository, "10.0.0.1, 10.0.0.2");
        MockHttpServletRequest directSpoof = new MockHttpServletRequest();
        directSpoof.setRemoteAddr("203.0.113.99");
        directSpoof.addHeader("X-Forwarded-For", "198.51.100.1");
        assertEquals("203.0.113.99", org.springframework.test.util.ReflectionTestUtils.invokeMethod(trustedController, "extractClientIp", directSpoof));

        MockHttpServletRequest validProxy = new MockHttpServletRequest();
        validProxy.setRemoteAddr("10.0.0.1");
        validProxy.addHeader("X-Forwarded-For", "1.1.1.1, 198.51.100.55, 10.0.0.2");
        assertEquals("198.51.100.55", org.springframework.test.util.ReflectionTestUtils.invokeMethod(trustedController, "extractClientIp", validProxy));

        MockHttpServletRequest malformedProxy = new MockHttpServletRequest();
        malformedProxy.setRemoteAddr("10.0.0.1");
        malformedProxy.addHeader("X-Forwarded-For", "evil.host.header");
        assertEquals("10.0.0.1", org.springframework.test.util.ReflectionTestUtils.invokeMethod(trustedController, "extractClientIp", malformedProxy));
    }

    @Test
    void consumerReportService_statusLifecyclePhotoCleanupAndManufacturerPiiMinimization() throws Exception {
        ConsumerReportRepository repo = mock(ConsumerReportRepository.class);
        PharmaGuardChaincodeService cc = mock(PharmaGuardChaincodeService.class);
        FileStorageConfig storage = new FileStorageConfig();
        Path uploadDir = tempDir.resolve("uploads");
        Files.createDirectories(uploadDir);
        org.springframework.test.util.ReflectionTestUtils.setField(storage, "uploadDir", uploadDir);
        ConsumerReportService realService = new ConsumerReportService(repo, cc, storage);

        // Status transition enforcement
        ConsumerReport report = new ConsumerReport();
        report.setId(5L);
        report.setPackageId("PKG-1");
        report.setReason(ReportReason.OTHER);
        report.setStatus(ReportStatus.RESOLVED);
        when(repo.findById(5L)).thenReturn(Optional.of(report));
        assertThrows(IllegalArgumentException.class, () ->
                realService.updateReportStatus(5L, ReportStatus.SUBMITTED, "Reopening", 77L));

        // ManufacturerReportResponse minimizes PII
        report.setReporterContact("secret-consumer@example.com");
        assertNull(ManufacturerReportResponse.from(report).getReporterContact());

        // Orphaned photo deleted if DB save fails
        when(cc.queryPackage("PKG-1")).thenReturn("{\"packageId\":\"PKG-1\"}");
        when(repo.findRecentByPackageAndIp(eq("PKG-1"), any(), any())).thenReturn(List.of());
        when(cc.verifyPackage("PKG-1", "CONSUMER")).thenReturn("{}");
        when(repo.save(any(ConsumerReport.class))).thenThrow(new RuntimeException("DB outage"));

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        MockMultipartFile photo = new MockMultipartFile("photo", "ev.png", "image/png", pngBytes);
        assertThrows(RuntimeException.class, () ->
                realService.createReport("PKG-1", "OTHER", "desc", "contact", photo, "127.0.0.1"));
        assertEquals(0L, Files.list(uploadDir).count());

        // UserAdminService self-disable and last-admin protection
        UserAdminService adminSvc = new UserAdminService(userRepository);
        User selfAdmin = new User();
        selfAdmin.setId(1L);
        selfAdmin.setUsername("admin1");
        selfAdmin.setRole(Role.ADMIN);
        selfAdmin.setEnabled(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(selfAdmin));
        assertThrows(IllegalArgumentException.class, () -> adminSvc.updateUserStatus(1L, false, "admin1"));

        when(userRepository.countByRoleAndEnabledTrue(Role.ADMIN)).thenReturn(1L);
        assertThrows(IllegalArgumentException.class, () -> adminSvc.updateUserStatus(1L, false, "other_admin"));
    }
}
