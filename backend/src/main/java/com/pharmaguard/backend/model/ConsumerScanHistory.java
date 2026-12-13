package com.pharmaguard.backend.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import java.time.LocalDateTime;

@Entity
@Table(name = "consumer_scan_history")
public class ConsumerScanHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String consumerEmail;

    @Column(nullable = false)
    private String packageId;

    @Column(nullable = false)
    private LocalDateTime scannedAt;

    @Column(nullable = false)
    private String provenanceStatus;

    @Column(nullable = false)
    private String expiryStatus;

    @Column(nullable = false)
    private String recallStatus;

    @Column(nullable = false)
    private String lifecycleState;

    @Column(nullable = false)
    private String anomalyFlag = "NONE";

    @Column
    private String anomalyReason;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getConsumerEmail() { return consumerEmail; }
    public void setConsumerEmail(String consumerEmail) { this.consumerEmail = consumerEmail; }
    public String getPackageId() { return packageId; }
    public void setPackageId(String packageId) { this.packageId = packageId; }
    public LocalDateTime getScannedAt() { return scannedAt; }
    public void setScannedAt(LocalDateTime scannedAt) { this.scannedAt = scannedAt; }
    public String getProvenanceStatus() { return provenanceStatus; }
    public void setProvenanceStatus(String provenanceStatus) { this.provenanceStatus = provenanceStatus; }
    public String getExpiryStatus() { return expiryStatus; }
    public void setExpiryStatus(String expiryStatus) { this.expiryStatus = expiryStatus; }
    public String getRecallStatus() { return recallStatus; }
    public void setRecallStatus(String recallStatus) { this.recallStatus = recallStatus; }
    public String getLifecycleState() { return lifecycleState; }
    public void setLifecycleState(String lifecycleState) { this.lifecycleState = lifecycleState; }
    public String getAnomalyFlag() { return anomalyFlag; }
    public void setAnomalyFlag(String anomalyFlag) { this.anomalyFlag = anomalyFlag; }
    public String getAnomalyReason() { return anomalyReason; }
    public void setAnomalyReason(String anomalyReason) { this.anomalyReason = anomalyReason; }
}
