package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.ManufacturerPackage;
import java.time.LocalDateTime;

public class ManufacturerPackageDetailResponse {

    private String packageId;
    private String productId;
    private String batchId;
    private String lastKnownState;
    private LocalDateTime createdAt;
    
    private String currentState;
    private String currentOwner;
    
    private String anomalyFlag;
    private String anomalyReason;

    public ManufacturerPackageDetailResponse() {}

    public String getPackageId() { return packageId; }
    public void setPackageId(String packageId) { this.packageId = packageId; }

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }

    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }

    public String getLastKnownState() { return lastKnownState; }
    public void setLastKnownState(String lastKnownState) { this.lastKnownState = lastKnownState; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getCurrentState() { return currentState; }
    public void setCurrentState(String currentState) { this.currentState = currentState; }

    public String getCurrentOwner() { return currentOwner; }
    public void setCurrentOwner(String currentOwner) { this.currentOwner = currentOwner; }

    public String getAnomalyFlag() { return anomalyFlag; }
    public void setAnomalyFlag(String anomalyFlag) { this.anomalyFlag = anomalyFlag; }

    public String getAnomalyReason() { return anomalyReason; }
    public void setAnomalyReason(String anomalyReason) { this.anomalyReason = anomalyReason; }
}
