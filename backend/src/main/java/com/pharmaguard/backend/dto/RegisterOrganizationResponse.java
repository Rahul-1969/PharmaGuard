package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.OrganizationStatus;

public class RegisterOrganizationResponse {
    private String username;
    private String orgName;
    private OrganizationStatus approvalStatus;

    public RegisterOrganizationResponse(String username, String orgName, OrganizationStatus approvalStatus) {
        this.username = username;
        this.orgName = orgName;
        this.approvalStatus = approvalStatus;
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    
    public String getOrgName() { return orgName; }
    public void setOrgName(String orgName) { this.orgName = orgName; }
    
    public OrganizationStatus getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(OrganizationStatus approvalStatus) { this.approvalStatus = approvalStatus; }
}
