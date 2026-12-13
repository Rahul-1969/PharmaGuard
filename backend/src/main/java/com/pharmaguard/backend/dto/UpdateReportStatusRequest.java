package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.ReportStatus;

public class UpdateReportStatusRequest {

    private ReportStatus status;
    private String reviewNotes;

    public UpdateReportStatusRequest() {}

    public ReportStatus getStatus() { return status; }
    public void setStatus(ReportStatus status) { this.status = status; }

    public String getReviewNotes() { return reviewNotes; }
    public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
}
