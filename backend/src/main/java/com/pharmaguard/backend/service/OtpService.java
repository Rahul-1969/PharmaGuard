package com.pharmaguard.backend.service;

import com.pharmaguard.backend.exception.InvalidOtpException;
import com.pharmaguard.backend.exception.OtpRateLimitExceededException;
import com.pharmaguard.backend.model.OtpCode;
import com.pharmaguard.backend.model.OtpPurpose;
import com.pharmaguard.backend.repository.OtpCodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

@Service
public class OtpService {

    private final OtpCodeRepository otpCodeRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public OtpService(OtpCodeRepository otpCodeRepository, EmailService emailService, PasswordEncoder passwordEncoder) {
        this.otpCodeRepository = otpCodeRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = null;
    }

    @Autowired
    public OtpService(
            OtpCodeRepository otpCodeRepository,
            EmailService emailService,
            PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager
    ) {
        this.otpCodeRepository = otpCodeRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = transactionManager != null ? new TransactionTemplate(transactionManager) : null;
    }

    public void generateAndSendOtp(String email, OtpPurpose purpose) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null || normalizedEmail.isEmpty()) {
            throw new IllegalArgumentException("Email must not be blank");
        }

        // Generate 6-digit OTP and BCrypt hash outside the DB transaction.
        int otpValue = 100000 + secureRandom.nextInt(900000);
        String otp = String.valueOf(otpValue);
        String otpHash = passwordEncoder.encode(otp);

        // Commit OTP invalidation + creation before calling external SMTP so we do not hold
        // DB connections/locks across network I/O and never assume DB rollback can unsend mail.
        OtpCode savedOtp = executeInTransaction(() -> {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime tenMinutesAgo = now.minusMinutes(10);
            int recentRequests = otpCodeRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(
                    normalizedEmail, purpose, tenMinutesAgo);

            if (recentRequests >= 3) {
                throw new OtpRateLimitExceededException("Too many OTP requests. Please try again later.");
            }

            List<OtpCode> previousActiveOtps = otpCodeRepository.findByEmailIgnoreCaseAndPurposeAndConsumedFalse(
                    normalizedEmail, purpose);
            if (previousActiveOtps != null && !previousActiveOtps.isEmpty()) {
                for (OtpCode previous : previousActiveOtps) {
                    previous.setConsumed(true);
                }
                otpCodeRepository.saveAll(previousActiveOtps);
            }

            OtpCode otpCode = new OtpCode();
            otpCode.setEmail(normalizedEmail);
            otpCode.setPurpose(purpose);
            otpCode.setOtpHash(otpHash);
            otpCode.setExpiresAt(now.plusMinutes(10));
            return otpCodeRepository.save(otpCode);
        });

        try {
            // Send OTP via Email (plaintext OTP is not logged or persisted)
            emailService.sendOtp(normalizedEmail, otp);
        } catch (RuntimeException ex) {
            // SMTP failed: mark only the newly persisted OTP unusable so it cannot be verified later.
            executeInTransaction(() -> {
                if (savedOtp != null) {
                    savedOtp.setConsumed(true);
                    otpCodeRepository.save(savedOtp);
                }
                return null;
            });
            throw ex;
        }
    }

    @Transactional(noRollbackFor = { InvalidOtpException.class, OtpRateLimitExceededException.class })
    public void verifyOtp(String email, OtpPurpose purpose, String submittedOtp) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null || normalizedEmail.isEmpty() || submittedOtp == null || submittedOtp.isBlank()) {
            throw new InvalidOtpException("Invalid or expired OTP");
        }
        LocalDateTime now = LocalDateTime.now();

        OtpCode otpCode = otpCodeRepository
                .findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
                        normalizedEmail, purpose, now)
                .orElseThrow(() -> new InvalidOtpException("Invalid or expired OTP"));

        if (otpCode.isConsumed() || otpCode.getExpiresAt() == null || !otpCode.getExpiresAt().isAfter(now)) {
            throw new InvalidOtpException("Invalid or expired OTP");
        }

        if (otpCode.getAttemptCount() >= 5) {
            throw new OtpRateLimitExceededException("Maximum OTP attempts exceeded. Please request a new OTP.");
        }

        otpCode.setAttemptCount(otpCode.getAttemptCount() + 1);

        if (!passwordEncoder.matches(submittedOtp.trim(), otpCode.getOtpHash())) {
            otpCodeRepository.save(otpCode);
            throw new InvalidOtpException("Invalid OTP");
        }

        otpCode.setConsumed(true);
        otpCodeRepository.save(otpCode);
    }

    private <T> T executeInTransaction(Supplier<T> work) {
        if (transactionTemplate == null) {
            return work.get();
        }
        return transactionTemplate.execute(status -> work.get());
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
