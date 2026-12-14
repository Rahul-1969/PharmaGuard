package com.pharmaguard.backend.repository;

import com.pharmaguard.backend.model.ConsumerScanHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConsumerScanHistoryRepository extends JpaRepository<ConsumerScanHistory, Long> {
    List<ConsumerScanHistory> findByConsumerEmailOrderByScannedAtDesc(String consumerEmail);
    List<ConsumerScanHistory> findByConsumerEmailIgnoreCaseOrderByScannedAtDesc(String consumerEmail);
    List<ConsumerScanHistory> findByPackageIdOrderByScannedAtDesc(String packageId);
}
