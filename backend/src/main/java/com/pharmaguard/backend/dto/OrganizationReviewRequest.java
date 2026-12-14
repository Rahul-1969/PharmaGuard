package com.pharmaguard.backend.dto;

import jakarta.validation.constraints.Size;

public class OrganizationReviewRequest {
    @Size(max = 255, message = "reviewNotes must not exceed 255 characters")
    private String reviewNotes;

    public String getReviewNotes() { return reviewNotes; }
    public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
}
