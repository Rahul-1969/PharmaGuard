package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.OrganizationResponse;
import com.pharmaguard.backend.dto.OrganizationReviewRequest;
import com.pharmaguard.backend.exception.PackageNotFoundException; // We'll mirror PackageNotFoundException for 404
import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.OrganizationStatus;
import com.pharmaguard.backend.repository.OrganizationRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/organizations")
public class OrganizationAdminController {

    private final OrganizationRepository organizationRepository;

    public OrganizationAdminController(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @GetMapping
    public ResponseEntity<List<OrganizationResponse>> listOrganizations(@RequestParam(required = false) OrganizationStatus status) {
        List<Organization> orgs = organizationRepository.findAll();
        if (status != null) {
            orgs = orgs.stream().filter(o -> o.getApprovalStatus() == status).collect(Collectors.toList());
        }
        List<OrganizationResponse> response = orgs.stream()
                .map(OrganizationResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrganizationResponse> getOrganization(@PathVariable Long id) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new PackageNotFoundException("Organization not found with id: " + id)); // Using PackageNotFoundException to mirror existing 404 pattern
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<OrganizationResponse> approveOrganization(@PathVariable Long id) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new PackageNotFoundException("Organization not found with id: " + id));
        
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        org.setApprovalStatus(OrganizationStatus.APPROVED);
        org.setReviewedBy(username);
        // We will leave reviewNotes as is or could clear it, but let's just leave it or allow setting.
        organizationRepository.save(org);
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<OrganizationResponse> rejectOrganization(@PathVariable Long id, @RequestBody OrganizationReviewRequest request) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new PackageNotFoundException("Organization not found with id: " + id));
        
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        org.setApprovalStatus(OrganizationStatus.REJECTED);
        org.setReviewedBy(username);
        org.setReviewNotes(request.getReviewNotes());
        organizationRepository.save(org);
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }

    @PostMapping("/{id}/suspend")
    public ResponseEntity<OrganizationResponse> suspendOrganization(@PathVariable Long id, @RequestBody OrganizationReviewRequest request) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new PackageNotFoundException("Organization not found with id: " + id));
        
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        org.setApprovalStatus(OrganizationStatus.SUSPENDED);
        org.setReviewedBy(username);
        org.setReviewNotes(request.getReviewNotes());
        organizationRepository.save(org);
        return ResponseEntity.ok(OrganizationResponse.from(org));
    }
}
