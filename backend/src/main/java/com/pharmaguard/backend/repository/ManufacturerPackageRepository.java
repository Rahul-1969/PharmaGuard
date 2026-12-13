package com.pharmaguard.backend.repository;

import com.pharmaguard.backend.model.ManufacturerPackage;
import com.pharmaguard.backend.model.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ManufacturerPackageRepository extends JpaRepository<ManufacturerPackage, Long> {
    List<ManufacturerPackage> findByOrganization(Organization organization);
    Optional<ManufacturerPackage> findByPackageId(String packageId);
}
