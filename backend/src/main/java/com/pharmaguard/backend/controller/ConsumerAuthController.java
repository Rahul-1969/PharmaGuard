package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.exception.InvalidOtpException;
import com.pharmaguard.backend.model.AccountType;
import com.pharmaguard.backend.model.OtpPurpose;
import com.pharmaguard.backend.model.Role;
import com.pharmaguard.backend.model.User;
import com.pharmaguard.backend.repository.UserRepository;
import com.pharmaguard.backend.security.JwtTokenProvider;
import com.pharmaguard.backend.service.OtpService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/public/auth/consumer")
public class ConsumerAuthController {

    private final OtpService otpService;
    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;

    public ConsumerAuthController(OtpService otpService, UserRepository userRepository, JwtTokenProvider jwtTokenProvider) {
        this.otpService = otpService;
        this.userRepository = userRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @PostMapping("/request-otp")
    public ResponseEntity<Map<String, String>> requestOtp(@RequestBody Map<String, String> request) {
        String email = request.get("email");
        if (email == null || email.trim().isEmpty()) {
            Map<String, String> res = new HashMap<>();
            res.put("error", "Email is required");
            return ResponseEntity.badRequest().body(res);
        }

        String trimmedEmail = email.trim();
        Optional<User> existingUser = userRepository.findByEmail(trimmedEmail);
        if (existingUser.isEmpty() || isEligibleConsumer(existingUser.get())) {
            otpService.generateAndSendOtp(trimmedEmail, OtpPurpose.CONSUMER_LOGIN);
        }

        Map<String, String> response = new HashMap<>();
        response.put("message", "OTP sent successfully if email is valid");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<Map<String, String>> verifyOtp(@RequestBody Map<String, String> request) {
        String email = request.get("email");
        String otp = request.get("otp");

        if (email == null || otp == null || email.trim().isEmpty() || otp.trim().isEmpty()) {
            Map<String, String> res = new HashMap<>();
            res.put("error", "Email and OTP are required");
            return ResponseEntity.badRequest().body(res);
        }

        email = email.trim();
        Optional<User> existingUser = userRepository.findByEmail(email);
        if (existingUser.isPresent() && !isEligibleConsumer(existingUser.get())) {
            throw new InvalidOtpException("Invalid or expired OTP");
        }

        otpService.verifyOtp(email, OtpPurpose.CONSUMER_LOGIN, otp.trim());

        // OTP verified successfully. Find or create user.
        User user;
        if (existingUser.isPresent()) {
            user = existingUser.get();
        } else {
            user = new User();
            user.setEmail(email);
            // Consumers don't have usernames in the same way, but it's required by the schema.
            user.setUsername(email); 
            user.setRole(Role.CONSUMER);
            user.setAccountType(AccountType.CONSUMER);
            user.setPassword(null);
            user = userRepository.save(user);
        }

        String token = jwtTokenProvider.generateToken(user.getUsername(), user.getRole());

        Map<String, String> response = new HashMap<>();
        response.put("token", token);
        response.put("email", user.getEmail());
        response.put("role", user.getRole().name());

        return ResponseEntity.ok(response);
    }

    private static boolean isEligibleConsumer(User user) {
        return user.getRole() == Role.CONSUMER
                && user.getAccountType() == AccountType.CONSUMER
                && user.isEnabled();
    }
}
