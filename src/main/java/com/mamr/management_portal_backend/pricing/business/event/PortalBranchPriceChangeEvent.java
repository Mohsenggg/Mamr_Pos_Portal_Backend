package com.mamr.management_portal_backend.pricing.business.event;

import java.time.Instant;
import java.util.UUID;

public record PortalBranchPriceChangeEvent(
        UUID branchProductPriceId,
        UUID targetBranchId,
        String operation,
        Instant occurredAt
) {

    public static PortalBranchPriceChangeEvent upserted(UUID branchProductPriceId, UUID targetBranchId, Instant occurredAt) {
        return new PortalBranchPriceChangeEvent(branchProductPriceId, targetBranchId, "UPSERT", occurredAt);
    }

    public static PortalBranchPriceChangeEvent softDeleted(UUID branchProductPriceId, UUID targetBranchId, Instant occurredAt) {
        return new PortalBranchPriceChangeEvent(branchProductPriceId, targetBranchId, "SOFT_DELETE", occurredAt);
    }
}
