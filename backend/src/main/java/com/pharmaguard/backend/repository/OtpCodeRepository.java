package com.pharmaguard.backend.repository;

import com.pharmaguard.backend.model.OtpCode;
import com.pharmaguard.backend.model.OtpPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OtpCode> findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
            String email, OtpPurpose purpose, LocalDateTime now);

    List<OtpCode> findByEmailIgnoreCaseAndPurposeAndConsumedFalse(String email, OtpPurpose purpose);

    int countByEmailIgnoreCaseAndPurposeAndCreatedAtAfter(String email, OtpPurpose purpose, LocalDateTime time);
}
