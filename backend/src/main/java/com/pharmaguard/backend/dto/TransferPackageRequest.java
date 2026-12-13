package com.pharmaguard.backend.dto;

public class TransferPackageRequest {
    private String packageId;
    private String currentOwner;
    private String newOwner;

    public TransferPackageRequest() {
    }

    public TransferPackageRequest(String packageId, String currentOwner, String newOwner) {
        this.packageId = packageId;
        this.currentOwner = currentOwner;
        this.newOwner = newOwner;
    }

    public String getPackageId() {
        return packageId;
    }

    public void setPackageId(String packageId) {
        this.packageId = packageId;
    }

    public String getCurrentOwner() {
        return currentOwner;
    }

    public void setCurrentOwner(String currentOwner) {
        this.currentOwner = currentOwner;
    }

    public String getNewOwner() {
        return newOwner;
    }

    public void setNewOwner(String newOwner) {
        this.newOwner = newOwner;
    }
}
