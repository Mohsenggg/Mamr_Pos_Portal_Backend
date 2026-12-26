package com.mamr.management_portal_backend.branch.persistence.repository;

import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends JpaRepository<Branch, UUID>, JpaSpecificationExecutor<Branch> {

    Optional<Branch> findByApiTokenHash(String apiTokenHash);

    boolean existsByCodeIgnoreCase(String code);

    List<Branch> findAllByOrderByCodeAsc();

    List<Branch> findAllByStatusOrderByCodeAsc(BranchStatus status);

    @Modifying
    @Query(value = """
            UPDATE branches
               SET last_sync_at = :syncTime,
                   app_version = :appVersion,
                   last_pulled_version = GREATEST(last_pulled_version, :sinceVersion),
                   updated_at = :syncTime
             WHERE id = :branchId
            """, nativeQuery = true)
    int updateSyncTelemetry(@Param("branchId") UUID branchId, @Param("sinceVersion") long sinceVersion, @Param("appVersion") String appVersion, @Param("syncTime") Instant syncTime);

    @Modifying
    @Query(value = """
            UPDATE branches
               SET last_sync_at = :syncTime,
                   app_version = :appVersion,
                   updated_at = :syncTime
             WHERE id = :branchId
            """, nativeQuery = true)
    int updatePushTelemetry(@Param("branchId") UUID branchId, @Param("appVersion") String appVersion, @Param("syncTime") Instant syncTime);
}
