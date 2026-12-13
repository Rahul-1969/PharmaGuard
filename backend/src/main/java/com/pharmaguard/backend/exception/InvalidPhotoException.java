package com.pharmaguard.backend.exception;

public class InvalidPhotoException extends RuntimeException {
    public InvalidPhotoException(String reason) {
        super("Invalid photo upload: " + reason);
    }
}
