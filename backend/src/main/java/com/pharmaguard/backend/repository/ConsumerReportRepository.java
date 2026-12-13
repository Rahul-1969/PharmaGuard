package com.pharmaguard.backend.repository;

import com.pharmaguard.backend.model.ConsumerReport;
import com.pharmaguard.backend.model.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ConsumerReportRepository extends JpaRepository<ConsumerReport, Long> {

    List<ConsumerReport> findByStatus(ReportStatus status);

    List<ConsumerReport> findByPackageId(String packageId);

    List<ConsumerReport> findByStatusAndPackageId(ReportStatus status, String packageId);

    List<ConsumerReport> findByPackageIdIn(List<String> packageIds);

    /**
     * Rate-limit check: returns any existing report for the same packageId + reporterIpHash
     * submitted within the given time window.
     */
    @Query("SELECT r FROM ConsumerReport r " +
           "WHERE r.packageId = :packageId " +
           "AND r.reporterIpHash = :ipHash " +
           "AND r.createdAt >= :since " +
           "ORDER BY r.createdAt DESC")
    List<ConsumerReport> findRecentByPackageAndIp(
            @Param("packageId") String packageId,
            @Param("ipHash") String ipHash,
            @Param("since") LocalDateTime since
    );
}
