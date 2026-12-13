package com.pharmaguard.backend.exception;

public class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException(String packageId) {
        super("Rate limit exceeded: a report for package '" + packageId
                + "' was already submitted recently from this location. Please wait before submitting again.");
    }
}
