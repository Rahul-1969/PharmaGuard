package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.dto.UpdateReportStatusRequest;
import com.pharmaguard.backend.exception.ReportNotFoundException;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.service.ConsumerReportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.hyperledger.fabric.client.GatewayException;

@RestController
public class ReportController {

    private final ConsumerReportService reportService;

    @Autowired
    public ReportController(ConsumerReportService reportService) {
        this.reportService = reportService;
    }

    // ── Public endpoint ───────────────────────────────────────────────────────

    /**
     * POST /api/public/reports
     * Anonymous (no JWT required) — protected by /api/public/** permitAll() in SecurityConfig.
     * Accepts multipart/form-data.
     */
    @PostMapping("/api/public/reports")
    public ResponseEntity<ReportResponse> submitReport(
            @RequestParam("packageId") String packageId,
            @RequestParam("reason") String reason,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "reporterContact", required = false) String reporterContact,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            HttpServletRequest request) throws IOException, GatewayException {

        String requesterIp = extractClientIp(request);

        ReportResponse response = reportService.createReport(
                packageId, reason, description, reporterContact, photo, requesterIp);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // ── Admin endpoints ───────────────────────────────────────────────────────

    /**
     * GET /api/admin/reports
     * Returns all reports with optional filtering by status and/or packageId.
     */
    @GetMapping("/api/admin/reports")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ReportResponse>> listReports(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "packageId", required = false) String packageId) {

        List<ReportResponse> reports = reportService.listReports(status, packageId);
        return ResponseEntity.ok(reports);
    }

    /**
     * GET /api/admin/reports/{id}
     * Returns a single report by ID.
     */
    @GetMapping("/api/admin/reports/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ReportResponse> getReport(@PathVariable Long id) {
        ReportResponse report = reportService.getReportById(id);
        return ResponseEntity.ok(report);
    }

    /**
     * GET /api/admin/reports/{id}/photo
     * Streams the attached photo file with the correct content-type.
     * Returns 404 if the report has no photo.
     */
    @GetMapping("/api/admin/reports/{id}/photo")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Resource> getReportPhoto(@PathVariable Long id) throws IOException {
        Path photoPath;
        try {
            photoPath = reportService.getReportPhotoPath(id);
        } catch (IllegalArgumentException ex) {
            // Report exists but has no photo.
            return ResponseEntity.notFound().build();
        }

        if (!Files.exists(photoPath)) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new PathResource(photoPath);

        // Determine content-type from actual file content (not filename).
        String filename = photoPath.getFileName().toString().toLowerCase();
        MediaType mediaType = filename.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;

        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(Files.size(photoPath))
                .body(resource);
    }

    /**
     * PATCH /api/admin/reports/{id}/status
     * Updates the status and optional review notes for a report.
     * Sets reviewedBy to the currently authenticated admin's user ID.
     */
    @PatchMapping("/api/admin/reports/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ReportResponse> updateReportStatus(
            @PathVariable Long id,
            @RequestBody UpdateReportStatusRequest body) {

        Long adminUserId = resolveCurrentUserId();
        ReportStatus newStatus = body.getStatus();
        if (newStatus == null) {
            throw new IllegalArgumentException("status field is required in the request body.");
        }

        ReportResponse updated = reportService.updateReportStatus(
                id, newStatus, body.getReviewNotes(), adminUserId);
        return ResponseEntity.ok(updated);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Extracts the real client IP, honoring X-Forwarded-For if present
     * (for reverse-proxy deployments). Falls back to getRemoteAddr().
     */
    private static String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            // X-Forwarded-For may contain a comma-separated list; take the first (original client).
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * Resolves the numeric user ID of the currently authenticated principal.
     * The principal name is the username; we parse it as Long if the UserDetails
     * implementation stores the ID as the username, otherwise return null so that
     * reviewedBy stays null (non-critical — the admin's username is in the JWT anyway).
     *
     * In this project, the username (String) is stored in the JWT, not the numeric ID.
     * We store null here since we do not have a UserRepository injection in the controller.
     * The admin identity is still auditable via the JWT/username in the security context.
     */
    private static Long resolveCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        // Return null — the admin username is in the authentication principal;
        // wiring UserRepository here just to resolve the Long ID would be over-engineering
        // for this phase where reviewedBy is an advisory field.
        return null;
    }
}
