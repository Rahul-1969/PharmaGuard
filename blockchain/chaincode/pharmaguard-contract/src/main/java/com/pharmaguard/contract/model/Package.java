package com.pharmaguard.contract.model;

import java.util.Objects;

import org.hyperledger.fabric.contract.annotation.DataType;
import org.hyperledger.fabric.contract.annotation.Property;

import com.owlike.genson.annotation.JsonProperty;

@DataType()
public final class Package {

    @Property()
    private final String packageId;

    @Property()
    private final String productId;

    @Property()
    private final String batchId;

    @Property()
    private final String manufacturer;

    @Property()
    private final String manufacturingDate;

    @Property()
    private final String expiryDate;

    @Property()
    private final String currentOwner;

    @Property()
    private final String currentState;

    @Property()
    private final boolean recallStatus;

    public String getPackageId() {
        return packageId;
    }

    public String getProductId() {
        return productId;
    }

    public String getBatchId() {
        return batchId;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getManufacturingDate() {
        return manufacturingDate;
    }

    public String getExpiryDate() {
        return expiryDate;
    }

    public String getCurrentOwner() {
        return currentOwner;
    }

    public String getCurrentState() {
        return currentState;
    }

    public boolean isRecallStatus() {
        return recallStatus;
    }

    public Package(@JsonProperty("packageId") final String packageId,
                   @JsonProperty("productId") final String productId,
                   @JsonProperty("batchId") final String batchId,
                   @JsonProperty("manufacturer") final String manufacturer,
                   @JsonProperty("manufacturingDate") final String manufacturingDate,
                   @JsonProperty("expiryDate") final String expiryDate,
                   @JsonProperty("currentOwner") final String currentOwner,
                   @JsonProperty("currentState") final String currentState,
                   @JsonProperty("recallStatus") final boolean recallStatus) {
        this.packageId = packageId;
        this.productId = productId;
        this.batchId = batchId;
        this.manufacturer = manufacturer;
        this.manufacturingDate = manufacturingDate;
        this.expiryDate = expiryDate;
        this.currentOwner = currentOwner;
        this.currentState = currentState;
        this.recallStatus = recallStatus;
    }

    @Override
    public boolean equals(final Object obj) {
        if (this == obj) {
            return true;
        }

        if ((obj == null) || (getClass() != obj.getClass())) {
            return false;
        }

        Package other = (Package) obj;

        return Objects.deepEquals(
                new String[] {getPackageId(), getProductId(), getBatchId(), getManufacturer(), getManufacturingDate(), getExpiryDate(), getCurrentOwner(), getCurrentState()},
                new String[] {other.getPackageId(), other.getProductId(), other.getBatchId(), other.getManufacturer(), other.getManufacturingDate(), other.getExpiryDate(), other.getCurrentOwner(), other.getCurrentState()})
                &&
                Objects.deepEquals(
                new boolean[] {isRecallStatus()},
                new boolean[] {other.isRecallStatus()});
    }

    @Override
    public int hashCode() {
        return Objects.hash(getPackageId(), getProductId(), getBatchId(), getManufacturer(), getManufacturingDate(), getExpiryDate(), getCurrentOwner(), getCurrentState(), isRecallStatus());
    }

    @Override
    public String toString() {
        return this.getClass().getSimpleName() + "@" + Integer.toHexString(hashCode()) + " [packageId=" + packageId
                + ", productId=" + productId + ", batchId=" + batchId + ", manufacturer=" + manufacturer
                + ", manufacturingDate=" + manufacturingDate + ", expiryDate=" + expiryDate
                + ", currentOwner=" + currentOwner + ", currentState=" + currentState
                + ", recallStatus=" + recallStatus + "]";
    }
}
