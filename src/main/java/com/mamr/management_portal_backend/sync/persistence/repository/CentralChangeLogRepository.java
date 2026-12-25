package com.mamr.management_portal_backend.sync.persistence.repository;

import com.mamr.management_portal_backend.sync.persistence.model.CentralChangeLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CentralChangeLogRepository extends JpaRepository<CentralChangeLog, Long> {

    @Query("""
            SELECT c FROM CentralChangeLog c
             WHERE c.syncVersion > :sinceVersion
               AND (c.targetBranchId IS NULL OR c.targetBranchId = :branchId)
             ORDER BY c.syncVersion ASC
            """)
    List<CentralChangeLog> findChangesForBranch(@Param("sinceVersion") long sinceVersion, @Param("branchId") UUID branchId, Pageable pageable);
}
