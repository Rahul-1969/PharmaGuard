package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.ReportReason;
import com.pharmaguard.backend.model.ReportStatus;

import java.time.LocalDateTime;

/**
 * Response DTO for consumer reports.
 * photoPath is never exposed; hasPhoto boolean is used instead.
 * reviewNotes and reviewedBy are included for admin detail views.
 */
public class ReportResponse {

    private Long id;
    private String packageId;
    private ReportReason reason;
    private String description;
    private String reporterContact;
    private ReportStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private boolean hasPhoto;
    private String reviewNotes;
    private Long reviewedBy;

    public ReportResponse() {}

    /** Factory method to build a ReportResponse from the JPA entity. */
    public static ReportResponse from(ConsumerReport report) {
        ReportResponse r = new ReportResponse();
        r.id = report.getId();
        r.packageId = report.getPackageId();
        r.reason = report.getReason();
        r.description = report.getDescription();
        r.reporterContact = report.getReporterContact();
        r.status = report.getStatus();
        r.createdAt = report.getCreatedAt();
        r.updatedAt = report.getUpdatedAt();
        r.hasPhoto = report.getPhotoPath() != null && !report.getPhotoPath().isBlank();
        r.reviewNotes = report.getReviewNotes();
        r.reviewedBy = report.getReviewedBy();
        return r;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getPackageId() { return packageId; }
    public void setPackageId(String packageId) { this.packageId = packageId; }

    public ReportReason getReason() { return reason; }
    public void setReason(ReportReason reason) { this.reason = reason; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getReporterContact() { return reporterContact; }
    public void setReporterContact(String reporterContact) { this.reporterContact = reporterContact; }

    public ReportStatus getStatus() { return status; }
    public void setStatus(ReportStatus status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public boolean isHasPhoto() { return hasPhoto; }
    public void setHasPhoto(boolean hasPhoto) { this.hasPhoto = hasPhoto; }

    public String getReviewNotes() { return reviewNotes; }
    public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }

    public Long getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(Long reviewedBy) { this.reviewedBy = reviewedBy; }
}
