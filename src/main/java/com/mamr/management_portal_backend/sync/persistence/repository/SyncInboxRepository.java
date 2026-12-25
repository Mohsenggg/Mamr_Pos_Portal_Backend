package com.mamr.management_portal_backend.sync.persistence.repository;

import com.mamr.management_portal_backend.sync.persistence.model.SyncInbox;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SyncInboxRepository extends JpaRepository<SyncInbox, UUID> {
}
