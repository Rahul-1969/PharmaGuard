package com.pharmaguard.backend.service;

import com.pharmaguard.backend.exception.InvalidOtpException;
import com.pharmaguard.backend.exception.OtpRateLimitExceededException;
import com.pharmaguard.backend.model.OtpCode;
import com.pharmaguard.backend.model.OtpPurpose;
import com.pharmaguard.backend.repository.OtpCodeRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
public class OtpService {

    private final OtpCodeRepository otpCodeRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public OtpService(OtpCodeRepository otpCodeRepository, EmailService emailService, PasswordEncoder passwordEncoder) {
        this.otpCodeRepository = otpCodeRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
    }

    public void generateAndSendOtp(String email, OtpPurpose purpose) {
        // Enforce rate limiting: e.g., max 3 OTP requests in the last 10 minutes
        LocalDateTime tenMinutesAgo = LocalDateTime.now().minusMinutes(10);
        int recentRequests = otpCodeRepository.countByEmailAndPurposeAndCreatedAtAfter(email, purpose, tenMinutesAgo);
        
        if (recentRequests >= 3) {
            throw new OtpRateLimitExceededException("Too many OTP requests. Please try again later.");
        }

        // Generate 6-digit OTP
        int otpValue = 100000 + secureRandom.nextInt(900000);
        String otp = String.valueOf(otpValue);

        // Hash OTP and save
        OtpCode otpCode = new OtpCode();
        otpCode.setEmail(email);
        otpCode.setPurpose(purpose);
        otpCode.setOtpHash(passwordEncoder.encode(otp));
        otpCode.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        otpCodeRepository.save(otpCode);

        // Send OTP via Email (plaintext OTP is not logged or persisted)
        emailService.sendOtp(email, otp);
    }

    public void verifyOtp(String email, OtpPurpose purpose, String submittedOtp) {
        LocalDateTime now = LocalDateTime.now();
        
        OtpCode otpCode = otpCodeRepository.findTopByEmailAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(email, purpose, now)
                .orElseThrow(() -> new InvalidOtpException("Invalid or expired OTP"));

        if (otpCode.getAttemptCount() >= 5) {
            throw new OtpRateLimitExceededException("Maximum OTP attempts exceeded. Please request a new OTP.");
        }

        otpCode.setAttemptCount(otpCode.getAttemptCount() + 1);
        
        if (!passwordEncoder.matches(submittedOtp, otpCode.getOtpHash())) {
            otpCodeRepository.save(otpCode);
            throw new InvalidOtpException("Invalid OTP");
        }

        otpCode.setConsumed(true);
        otpCodeRepository.save(otpCode);
    }
}
