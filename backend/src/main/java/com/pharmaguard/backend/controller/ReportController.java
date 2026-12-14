package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.dto.UpdateReportStatusRequest;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.ConsumerReportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.hyperledger.fabric.client.GatewayException;

@RestController
public class ReportController {

    private static final Pattern IPV4_LITERAL = Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$");
    private static final Pattern IPV6_CANDIDATE = Pattern.compile("^[0-9a-fA-F:]+$");

    private final ConsumerReportService reportService;
    private final UserRepository userRepository;
    private Set<String> trustedProxies = Set.of();

    public ReportController(ConsumerReportService reportService) {
        this(reportService, null, "");
    }

    @Autowired
    public ReportController(
            ConsumerReportService reportService,
            UserRepository userRepository,
            @Value("${app.rate-limit.trusted-proxies:}") String trustedProxiesRaw
    ) {
        this.reportService = reportService;
        this.userRepository = userRepository;
        this.trustedProxies = parseTrustedProxies(trustedProxiesRaw);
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

        requireEnabledAdminUser();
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
        requireEnabledAdminUser();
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
        requireEnabledAdminUser();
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
            @RequestBody(required = false) UpdateReportStatusRequest body) {

        Long adminUserId = resolveCurrentUserId();
        if (body == null || body.getStatus() == null) {
            throw new IllegalArgumentException("status field is required in the request body.");
        }
        ReportStatus newStatus = body.getStatus();

        ReportResponse updated = reportService.updateReportStatus(
                id, newStatus, body.getReviewNotes(), adminUserId);
        return ResponseEntity.ok(updated);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Resolves client IP using remoteAddr by default. Honors X-Forwarded-For right-to-left
     * only when the direct connection originates from an explicitly configured trusted proxy
     * and only for syntactically valid IP literals.
     */
    String extractClientIp(HttpServletRequest request) {
        String rawRemote = request.getRemoteAddr();
        String normalizedRemote = normalizeIpLiteral(rawRemote);
        String fallbackIp = normalizedRemote != null ? normalizedRemote : (rawRemote != null ? rawRemote : "unknown");

        if (normalizedRemote == null || !trustedProxies.contains(normalizedRemote)) {
            return fallbackIp;
        }

        String xff = request.getHeader("X-Forwarded-For");
        if (xff == null || xff.isBlank()) {
            return fallbackIp;
        }

        String[] hops = xff.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String hop = normalizeIpLiteral(hops[i]);
            if (hop == null) {
                return fallbackIp;
            }
            if (!trustedProxies.contains(hop)) {
                return hop;
            }
        }
        return fallbackIp;
    }

    private static Set<String> parseTrustedProxies(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        Set<String> parsed = new LinkedHashSet<>();
        Arrays.stream(raw.split(","))
                .map(ReportController::normalizeIpLiteral)
                .filter(ip -> ip != null && !ip.isEmpty())
                .forEach(parsed::add);
        return Set.copyOf(parsed);
    }

    private static String normalizeIpLiteral(String candidate) {
        if (candidate == null) {
            return null;
        }
        String trimmed = candidate.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length() > 2) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        if (!IPV4_LITERAL.matcher(trimmed).matches()
                && !(trimmed.contains(":") && IPV6_CANDIDATE.matcher(trimmed).matches())) {
            return null;
        }
        try {
            return InetAddress.getByName(trimmed).getHostAddress();
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private User requireEnabledAdminUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new AccessDeniedException("Authentication required");
        }
        if (userRepository == null) {
            return null;
        }
        User user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated user not found"));
        if (!user.isEnabled()) {
            throw new AccessDeniedException("User account is disabled");
        }
        return user;
    }

    private Long resolveCurrentUserId() {
        User user = requireEnabledAdminUser();
        return user != null ? user.getId() : null;
    }
}
