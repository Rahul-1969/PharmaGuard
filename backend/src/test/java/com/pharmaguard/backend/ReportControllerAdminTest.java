package com.pharmaguard.backend;

import com.pharmaguard.backend.controller.ReportController;
import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.model.ReportReason;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.security.JwtAuthenticationEntryPoint;
import com.pharmaguard.backend.security.JwtAuthenticationFilter;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.security.SecurityConfig;
import com.pharmaguard.backend.service.ConsumerReportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    @TempDir
    Path tempDir;

    @Test
    void updateReportStatus_acceptsEscalatedAndValidBackendStatusesRejectsLegacyValues() throws Exception {
        ReportResponse escalated = new ReportResponse();
        escalated.setId(10L);
        escalated.setPackageId("PKG-1");
        escalated.setReason(ReportReason.SUSPECTED_COUNTERFEIT);
        escalated.setDescription("tampered");
        escalated.setStatus(ReportStatus.ESCALATED_TO_AUTHORITY);
        escalated.setCreatedAt(LocalDateTime.now());
        escalated.setUpdatedAt(LocalDateTime.now());
        escalated.setHasPhoto(true);
        escalated.setReviewNotes("Escalating");
        when(reportService.updateReportStatus(eq(10L), eq(ReportStatus.ESCALATED_TO_AUTHORITY), eq("Escalating"), isNull()))
                .thenReturn(escalated);

        mockMvc.perform(patch("/api/admin/reports/10/status")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ESCALATED_TO_AUTHORITY\",\"reviewNotes\":\"Escalating\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ESCALATED_TO_AUTHORITY"));

        mockMvc.perform(patch("/api/admin/reports/10/status")
                        .with(user("test_admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PENDING_REVIEW\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReportPhoto_requiresAdminRoleAndStreamsAuthenticatedBytes() throws Exception {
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
}
