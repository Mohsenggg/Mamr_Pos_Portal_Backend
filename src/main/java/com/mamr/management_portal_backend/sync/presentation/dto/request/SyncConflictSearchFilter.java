package com.mamr.management_portal_backend.sync.presentation.dto.request;

import com.mamr.management_portal_backend.sync.persistence.model.SyncConflictStatus;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflictType;
import lombok.Data;

import java.util.UUID;

@Data
public class SyncConflictSearchFilter {

    private UUID branchId;
    private SyncConflictStatus status;
    private SyncConflictType conflictType;
}
