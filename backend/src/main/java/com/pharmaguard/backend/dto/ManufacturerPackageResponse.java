package com.pharmaguard.backend.dto;

import com.pharmaguard.backend.model.ManufacturerPackage;
import java.time.LocalDateTime;

public class ManufacturerPackageResponse {

    private String packageId;
    private String productId;
    private String batchId;
    private String lastKnownState;
    private LocalDateTime createdAt;

    public ManufacturerPackageResponse() {}

    public static ManufacturerPackageResponse from(ManufacturerPackage pkg) {
        ManufacturerPackageResponse r = new ManufacturerPackageResponse();
        r.packageId = pkg.getPackageId();
        r.productId = pkg.getProductId();
        r.batchId = pkg.getBatchId();
        r.lastKnownState = pkg.getLastKnownState();
        r.createdAt = pkg.getCreatedAt();
        return r;
    }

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
}
