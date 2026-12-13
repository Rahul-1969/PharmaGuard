package com.pharmaguard.backend.exception;

public class OrganizationNotApprovedException extends RuntimeException {
    public OrganizationNotApprovedException(String message) {
        super(message);
    }
}
