package com.pharmaguard.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pharmaguard.backend.model.ConsumerScanHistory;
import com.pharmaguard.backend.repository.ConsumerScanHistoryRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ScanAnomalyService {

    private final ConsumerScanHistoryRepository scanHistoryRepository;

    public ScanAnomalyService(ConsumerScanHistoryRepository scanHistoryRepository) {
        this.scanHistoryRepository = scanHistoryRepository;
    }

    public AnomalyResult evaluate(String packageId, String consumerEmail, JsonNode verifyResult, JsonNode packageNode, ConsumerScanHistoryRepository repo) {
        String currentState = packageNode.path("currentState").asText("");
        String recallStatus = verifyResult.path("recallStatus").asText("");
        String expiryStatus = verifyResult.path("expiryStatus").asText("");
        String provenanceStatus = verifyResult.path("provenanceStatus").asText("");

        if ("RECALLED".equals(currentState) || "EXPIRED".equals(currentState) || "BLOCKED".equals(currentState) ||
            "RECALLED".equals(recallStatus) || "BLOCKED".equals(recallStatus) ||
            "EXPIRED".equals(expiryStatus)) {
            return new AnomalyResult("RECALL_OR_EXPIRY", "Package is recalled, expired, or blocked.");
        }

        if ("SOLD".equals(currentState) || "RETURNED".equals(currentState)) {
            return new AnomalyResult("SOLD_RESCAN", "Package has already reached a post-sale lifecycle state but is being verified again.");
        }

        if ("PROVENANCE_CONFLICT".equals(provenanceStatus)) {
            return new AnomalyResult("PROVENANCE_CONFLICT", "Recorded custodian does not match the verification context \u2014 possible identity/provenance inconsistency.");
        }

        LocalDateTime twentyFourHoursAgo = LocalDateTime.now().minusHours(24);
        List<ConsumerScanHistory> recentScans = repo.findByPackageIdOrderByScannedAtDesc(packageId)
                .stream()
                .filter(scan -> !scan.getScannedAt().isBefore(twentyFourHoursAgo))
                .toList();

        Set<String> distinctEmails = new HashSet<>();
        if (consumerEmail != null && !consumerEmail.isBlank()) {
            distinctEmails.add(consumerEmail.trim().toLowerCase(Locale.ROOT)); // Include the current scan about to be recorded
        }
        for (ConsumerScanHistory scan : recentScans) {
            if (scan.getConsumerEmail() != null && !scan.getConsumerEmail().isBlank()) {
                distinctEmails.add(scan.getConsumerEmail().trim().toLowerCase(Locale.ROOT));
            }
        }

        if (distinctEmails.size() >= 2) {
            return new AnomalyResult("REPEAT_SCAN", "This package has been scanned by multiple different consumer accounts within the last 24 hours.");
        }

        // MULTIPLE_SUSPICIOUS_SCANS is reserved for future use

        return new AnomalyResult("NONE", null);
    }
}
