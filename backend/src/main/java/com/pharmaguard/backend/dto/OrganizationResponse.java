package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.model.OrganizationType;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;

import java.time.LocalDateTime;

public class OrganizationResponse {

    private Long id;
    private String orgName;
    private OrganizationType orgType;
    private OrganizationStatus approvalStatus;
    private String reviewedBy;
    private String reviewNotes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private OwningUserSummary owningUser;

    public OrganizationResponse() {}

    public static OrganizationResponse from(Organization org) {
        if (org == null) {
            return null;
        }
        OrganizationResponse dto = new OrganizationResponse();
        dto.id = org.getId();
        dto.orgName = org.getOrgName();
        dto.orgType = org.getOrgType();
        dto.approvalStatus = org.getApprovalStatus();
        dto.reviewedBy = org.getReviewedBy();
        dto.reviewNotes = org.getReviewNotes();
        dto.createdAt = org.getCreatedAt();
        dto.updatedAt = org.getUpdatedAt();
        dto.owningUser = OwningUserSummary.from(org.getOwningUser());
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getOrgName() { return orgName; }
    public void setOrgName(String orgName) { this.orgName = orgName; }

    public OrganizationType getOrgType() { return orgType; }
    public void setOrgType(OrganizationType orgType) { this.orgType = orgType; }

    public OrganizationStatus getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(OrganizationStatus approvalStatus) { this.approvalStatus = approvalStatus; }

    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }

    public String getReviewNotes() { return reviewNotes; }
    public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public OwningUserSummary getOwningUser() { return owningUser; }
    public void setOwningUser(OwningUserSummary owningUser) { this.owningUser = owningUser; }

    public static class OwningUserSummary {
        private Long id;
        private String username;
        private String email;
        private Role role;
        private AccountType accountType;
        private boolean enabled;
        private LocalDateTime createdAt;

        public OwningUserSummary() {}

        public static OwningUserSummary from(User user) {
            if (user == null) {
                return null;
            }
            OwningUserSummary summary = new OwningUserSummary();
            summary.id = user.getId();
            summary.username = user.getUsername();
            summary.email = user.getEmail();
            summary.role = user.getRole();
            summary.accountType = user.getAccountType();
            summary.enabled = user.isEnabled();
            summary.createdAt = user.getCreatedAt();
            return summary;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }

        public Role getRole() { return role; }
        public void setRole(Role role) { this.role = role; }

        public AccountType getAccountType() { return accountType; }
        public void setAccountType(AccountType accountType) { this.accountType = accountType; }

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    }
}
