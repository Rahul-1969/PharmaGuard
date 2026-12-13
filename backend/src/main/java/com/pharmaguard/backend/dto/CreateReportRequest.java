package com.pharmaguard.backend.dto;

/**
 * DTO for the public multipart/form-data report submission.
 * The photo file itself is handled as a separate MultipartFile parameter
 * in the controller, not included here.
 */
public class CreateReportRequest {

    private String packageId;
    private String reason;
    private String description;
    private String reporterContact;

    public CreateReportRequest() {}

    public String getPackageId() { return packageId; }
    public void setPackageId(String packageId) { this.packageId = packageId; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getReporterContact() { return reporterContact; }
    public void setReporterContact(String reporterContact) { this.reporterContact = reporterContact; }
}
