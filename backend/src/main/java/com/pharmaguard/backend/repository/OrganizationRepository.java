package com.pharmaguard.backend.repository;

import com.pharmaguard.backend.model.Organization;
import com.pharmaguard.backend.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<Organization, Long> {
    Optional<Organization> findByOwningUser(User user);
    List<Organization> findByOrgName(String orgName);

    @Query("SELECT COUNT(o) > 0 FROM Organization o WHERE LOWER(TRIM(o.orgName)) = LOWER(TRIM(:orgName))")
    boolean existsByNormalizedOrgName(@Param("orgName") String orgName);
}
