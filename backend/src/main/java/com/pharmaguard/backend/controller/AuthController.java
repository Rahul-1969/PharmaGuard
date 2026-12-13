package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.dto.LoginOtpRequiredResponse;
import com.pharmaguard.backend.dto.LoginRequest;
import com.pharmaguard.backend.dto.LoginResponse;
import com.pharmaguard.backend.dto.Verify2faRequest;
import com.pharmaguard.backend.exception.InvalidCredentialsException;
import com.pharmaguard.backend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        try {
            authService.authenticateAndSendOtp(request);
            return ResponseEntity.ok(new LoginOtpRequiredResponse(true, "OTP sent to registered email"));
        } catch (InvalidCredentialsException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid username or password");
        }
    }
    
    @PostMapping("/verify-2fa")
    public ResponseEntity<LoginResponse> verify2fa(@Valid @RequestBody Verify2faRequest request) {
        LoginResponse response = authService.completeLogin(request);
        return ResponseEntity.ok(response);
    }
}
