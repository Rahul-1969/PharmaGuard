package com.pharmaguard.backend.repository;

import com.pharmaguard.backend.model.OtpCode;
import com.pharmaguard.backend.model.OtpPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {
    Optional<OtpCode> findTopByEmailAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(String email, OtpPurpose purpose, LocalDateTime now);
    
    int countByEmailAndPurposeAndCreatedAtAfter(String email, OtpPurpose purpose, LocalDateTime time);
}
