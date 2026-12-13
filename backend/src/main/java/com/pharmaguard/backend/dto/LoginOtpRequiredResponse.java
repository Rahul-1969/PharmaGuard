package com.pharmaguard.backend.dto;

public class LoginOtpRequiredResponse {
    private boolean otpRequired;
    private String message;

    public LoginOtpRequiredResponse(boolean otpRequired, String message) {
        this.otpRequired = otpRequired;
        this.message = message;
    }

    public boolean isOtpRequired() { return otpRequired; }
    public void setOtpRequired(boolean otpRequired) { this.otpRequired = otpRequired; }
    
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
