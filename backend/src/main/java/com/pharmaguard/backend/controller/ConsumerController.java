package com.pharmaguard.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmaguard.backend.model.ConsumerScanHistory;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.ConsumerScanHistoryRepository;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import com.pharmaguard.backend.service.ScanAnomalyService;
import com.pharmaguard.backend.service.AnomalyResult;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/consumer")
public class ConsumerController {

    private final PharmaGuardChaincodeService chaincodeService;
    private final ConsumerScanHistoryRepository scanHistoryRepository;
    private final UserRepository userRepository;
    private final ScanAnomalyService scanAnomalyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ConsumerController(PharmaGuardChaincodeService chaincodeService, 
                              ConsumerScanHistoryRepository scanHistoryRepository, 
                              UserRepository userRepository,
                              ScanAnomalyService scanAnomalyService) {
        this.chaincodeService = chaincodeService;
        this.scanHistoryRepository = scanHistoryRepository;
        this.userRepository = userRepository;
        this.scanAnomalyService = scanAnomalyService;
    }

    @GetMapping("/verify/{packageId}")
    @PreAuthorize("hasRole('CONSUMER')")
    public ResponseEntity<String> verifyPackage(@PathVariable String packageId) throws Exception {
        String verifyingParty = "";
        String result = chaincodeService.verifyPackage(packageId, verifyingParty);

        // Record scan history
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AccessDeniedException("Authenticated consumer account not found"));
        if (!user.isEnabled()) {
            throw new AccessDeniedException("Consumer account is disabled");
        }

        if (user.getEmail() != null) {
            JsonNode rootNode = objectMapper.readTree(result);
            
            String packageData = chaincodeService.queryPackage(packageId);
            JsonNode packageNode = objectMapper.readTree(packageData);
            
            ConsumerScanHistory history = new ConsumerScanHistory();
            history.setConsumerEmail(user.getEmail());
            history.setPackageId(packageId);
            history.setScannedAt(LocalDateTime.now());
            history.setProvenanceStatus(rootNode.path("provenanceStatus").asText("UNKNOWN"));
            history.setExpiryStatus(rootNode.path("expiryStatus").asText("UNKNOWN"));
            history.setRecallStatus(rootNode.path("recallStatus").asText("UNKNOWN"));
            history.setLifecycleState(packageNode.path("currentState").asText("UNKNOWN"));
            
            AnomalyResult anomalyResult = scanAnomalyService.evaluate(packageId, user.getEmail(), rootNode, packageNode, scanHistoryRepository);
            
            history.setAnomalyFlag(anomalyResult.flag());
            history.setAnomalyReason(anomalyResult.reason());
            
            scanHistoryRepository.save(history);

            if (rootNode instanceof ObjectNode rootObjNode) {
                rootObjNode.put("anomalyFlag", anomalyResult.flag());
                if (anomalyResult.reason() != null) {
                    rootObjNode.put("anomalyReason", anomalyResult.reason());
                }
                return ResponseEntity.ok(objectMapper.writeValueAsString(rootObjNode));
            }
        }

        return ResponseEntity.ok(result);
    }

    @GetMapping("/scan-history")
    @PreAuthorize("hasRole('CONSUMER')")
    public ResponseEntity<List<ConsumerScanHistory>> getScanHistory() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AccessDeniedException("Authenticated consumer account not found"));
        if (!user.isEnabled()) {
            throw new AccessDeniedException("Consumer account is disabled");
        }

        if (user.getEmail() == null) {
            return ResponseEntity.badRequest().build();
        }

        List<ConsumerScanHistory> history = scanHistoryRepository.findByConsumerEmailIgnoreCaseOrderByScannedAtDesc(user.getEmail());
        return ResponseEntity.ok(history);
    }
}
