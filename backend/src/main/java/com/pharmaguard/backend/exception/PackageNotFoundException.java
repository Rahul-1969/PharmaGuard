package com.pharmaguard.backend.exception;

public class PackageNotFoundException extends RuntimeException {
    public PackageNotFoundException(String packageId) {
        super("Package not found: '" + packageId + "'. Cannot submit a report for a package that does not exist on the blockchain.");
    }
}
