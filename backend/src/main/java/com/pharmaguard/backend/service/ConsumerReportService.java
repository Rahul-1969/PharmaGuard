package com.pharmaguard.backend.service;

import com.pharmaguard.backend.config.FileStorageConfig;
import com.pharmaguard.backend.dto.ReportResponse;
import com.pharmaguard.backend.exception.InvalidPhotoException;
import com.pharmaguard.backend.exception.PackageNotFoundException;
import com.pharmaguard.backend.exception.RateLimitExceededException;
import com.pharmaguard.backend.exception.ReportNotFoundException;
import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.ReportReason;
import com.pharmaguard.backend.model.ReportStatus;
import com.pharmaguard.backend.repository.ConsumerReportRepository;
import org.hyperledger.fabric.client.GatewayException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ConsumerReportService {

    /** Maximum allowed photo size: 5 MB */
    private static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;

    /** Rate-limit window: 10 minutes */
    private static final int RATE_LIMIT_MINUTES = 10;

    /** JPEG magic bytes: FF D8 FF */
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    /** PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A */
    private static final byte[] PNG_MAGIC = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final ConsumerReportRepository reportRepository;
    private final PharmaGuardChaincodeService chaincodeService;
    private final FileStorageConfig fileStorageConfig;

    @Autowired
    public ConsumerReportService(
            ConsumerReportRepository reportRepository,
            PharmaGuardChaincodeService chaincodeService,
            FileStorageConfig fileStorageConfig) {
        this.reportRepository = reportRepository;
        this.chaincodeService = chaincodeService;
        this.fileStorageConfig = fileStorageConfig;
    }

    // ── Public submission ─────────────────────────────────────────────────────

    /**
     * Creates and persists a new consumer report.
     *
     * <ol>
     *   <li>Verifies the package exists on-chain (queryPackage).</li>
     *   <li>Rate-limits: rejects if same packageId + hashed IP submitted within 10 minutes.</li>
     *   <li>Validates and stores the photo if provided (magic-byte check, size cap, random filename).</li>
     *   <li>Captures a verification snapshot (verifyPackage).</li>
     *   <li>Persists the ConsumerReport with status SUBMITTED.</li>
     * </ol>
     */
    public ReportResponse createReport(
            String packageId,
            String reasonStr,
            String description,
            String reporterContact,
            MultipartFile photoFile,
            String requesterIp) throws IOException, GatewayException {

        // 1. Verify the package exists on-chain — reuse existing chaincode service, no duplication.
        try {
            String queryResult = chaincodeService.queryPackage(packageId);
            // The chaincode returns an empty body or throws GatewayException if not found.
            // Guard against an explicitly empty response as well.
            if (queryResult == null || queryResult.isBlank()) {
                throw new PackageNotFoundException(packageId);
            }
        } catch (GatewayException ex) {
            String msg = ex.getMessage() != null ? ex.getMessage() : "";
            if (msg.contains("does not exist") || msg.contains("not found")) {
                throw new PackageNotFoundException(packageId);
            }
            // For any other gateway error (e.g. network issue) re-throw so the global handler maps it.
            throw ex;
        }

        // 2. Parse and validate the reason enum.
        ReportReason reason;
        try {
            reason = ReportReason.valueOf(reasonStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid report reason: '" + reasonStr +
                    "'. Valid values: SUSPECTED_COUNTERFEIT, PACKAGING_TAMPERED, " +
                    "PROVENANCE_MISMATCH, EXPIRED_BUT_SOLD, RECALLED_BUT_AVAILABLE, OTHER");
        }

        // 3. Rate-limit check using hashed IP.
        String ipHash = hashIp(requesterIp);
        LocalDateTime since = LocalDateTime.now().minusMinutes(RATE_LIMIT_MINUTES);
        List<ConsumerReport> recent = reportRepository.findRecentByPackageAndIp(packageId, ipHash, since);
        if (!recent.isEmpty()) {
            throw new RateLimitExceededException(packageId);
        }

        // 4. Photo validation and storage (if provided).
        String photoPath = null;
        if (photoFile != null && !photoFile.isEmpty()) {
            photoPath = validateAndStorePhoto(photoFile);
        }

        // 5. Capture verification snapshot — reuse existing chaincode service.
        String verificationSnapshot = null;
        try {
            verificationSnapshot = chaincodeService.verifyPackage(packageId, "CONSUMER");
        } catch (GatewayException ex) {
            // Snapshot is best-effort; do not fail the report submission if this call fails.
            verificationSnapshot = "{\"error\":\"snapshot unavailable\",\"reason\":\"" +
                    sanitizeForJson(ex.getMessage()) + "\"}";
        }

        // 6. Build and persist the report.
        ConsumerReport report = new ConsumerReport();
        report.setPackageId(packageId);
        report.setReason(reason);
        report.setDescription(description);
        report.setReporterContact(reporterContact);
        report.setPhotoPath(photoPath);
        report.setVerificationSnapshot(verificationSnapshot);
        report.setStatus(ReportStatus.SUBMITTED);
        report.setReporterIpHash(ipHash);

        ConsumerReport saved = reportRepository.save(report);
        return ReportResponse.from(saved);
    }

    // ── Admin operations ──────────────────────────────────────────────────────

    public List<ReportResponse> listReports(String statusFilter, String packageIdFilter) {
        List<ConsumerReport> reports;

        boolean hasStatus = statusFilter != null && !statusFilter.isBlank();
        boolean hasPkg    = packageIdFilter != null && !packageIdFilter.isBlank();

        if (hasStatus && hasPkg) {
            ReportStatus status = ReportStatus.valueOf(statusFilter.toUpperCase());
            reports = reportRepository.findByStatusAndPackageId(status, packageIdFilter);
        } else if (hasStatus) {
            ReportStatus status = ReportStatus.valueOf(statusFilter.toUpperCase());
            reports = reportRepository.findByStatus(status);
        } else if (hasPkg) {
            reports = reportRepository.findByPackageId(packageIdFilter);
        } else {
            reports = reportRepository.findAll();
        }

        return reports.stream().map(ReportResponse::from).collect(Collectors.toList());
    }

    public ReportResponse getReportById(Long id) {
        ConsumerReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(id));
        return ReportResponse.from(report);
    }

    public ReportResponse updateReportStatus(Long id, ReportStatus newStatus, String reviewNotes, Long adminUserId) {
        ConsumerReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(id));
        report.setStatus(newStatus);
        report.setReviewNotes(reviewNotes);
        report.setReviewedBy(adminUserId);
        // updatedAt is managed by @PreUpdate
        ConsumerReport saved = reportRepository.save(report);
        return ReportResponse.from(saved);
    }

    /**
     * Returns the filesystem Path to the photo for the given report.
     * Throws ReportNotFoundException if the report doesn't exist,
     * or IllegalArgumentException if no photo was attached.
     */
    public Path getReportPhotoPath(Long id) {
        ConsumerReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(id));
        if (report.getPhotoPath() == null || report.getPhotoPath().isBlank()) {
            throw new IllegalArgumentException("Report " + id + " has no photo attached.");
        }
        return Path.of(report.getPhotoPath());
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Validates the uploaded file using magic bytes (not extension or declared MIME type),
     * enforces the size cap, generates a random server-side filename,
     * writes to the configured upload directory, and returns the absolute path string.
     */
    private String validateAndStorePhoto(MultipartFile photoFile) throws IOException {
        // Size check first (before reading full stream).
        if (photoFile.getSize() > MAX_PHOTO_BYTES) {
            throw new InvalidPhotoException(
                    "File size " + photoFile.getSize() + " bytes exceeds the 5 MB limit.");
        }

        // Read magic bytes from the stream to determine file type.
        byte[] header = new byte[PNG_MAGIC.length]; // 8 bytes covers both JPEG (3) and PNG (8)
        try (InputStream is = photoFile.getInputStream()) {
            int read = is.read(header, 0, header.length);
            if (read < JPEG_MAGIC.length) {
                throw new InvalidPhotoException("File is too small to be a valid image.");
            }
        }

        String extension;
        if (startsWith(header, JPEG_MAGIC)) {
            extension = ".jpg";
        } else if (startsWith(header, PNG_MAGIC)) {
            extension = ".png";
        } else {
            throw new InvalidPhotoException(
                    "Only JPEG and PNG images are accepted. " +
                    "The uploaded file does not match a recognised image format (magic-byte check failed). " +
                    "Renaming a non-image file to .jpg or .png does not bypass this check.");
        }

        // Generate a random server-side filename — never trust the client-supplied name.
        String filename = UUID.randomUUID().toString() + extension;
        Path destination = fileStorageConfig.getUploadDir().resolve(filename);

        // Write the full file to disk.
        try (InputStream is = photoFile.getInputStream()) {
            Files.copy(is, destination, StandardCopyOption.REPLACE_EXISTING);
        }

        return destination.toString();
    }

    /** True if {@code data} starts with every byte in {@code prefix}. */
    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }

    /** SHA-256 hex digest of the requester's IP address for privacy-safe rate limiting. */
    private static String hashIp(String ip) {
        if (ip == null) return "unknown";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(ip.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed to be present in every JVM — this cannot happen in practice.
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /** Minimal JSON string escaping for embedding error messages in JSON snippets. */
    private static String sanitizeForJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
