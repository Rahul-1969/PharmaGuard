package com.pharmaguard.backend.exception;

public class PackageStateConflictException extends RuntimeException {
    public PackageStateConflictException(String message) {
        super(message);
    }
}
