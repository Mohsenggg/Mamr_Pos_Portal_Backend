package com.mamr.management_portal_backend.sync.persistence.model;

public enum SyncConflictType {
    DUPLICATE_BARCODE,
    DUPLICATE_LOOKUP_KEY,
    STALE_REVISION,
    STALE_PRICE_REVISION
}
