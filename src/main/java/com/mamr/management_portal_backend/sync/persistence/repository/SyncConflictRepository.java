package com.mamr.management_portal_backend.sync.persistence.repository;

import com.mamr.management_portal_backend.sync.persistence.model.SyncConflict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface SyncConflictRepository extends JpaRepository<SyncConflict, UUID>, JpaSpecificationExecutor<SyncConflict> {
}
