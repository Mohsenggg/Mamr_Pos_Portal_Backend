package com.mamr.management_portal_backend.catalog.business.event;

import java.time.Instant;
import java.util.UUID;

public record PortalCatalogChangeEvent(
        String eventType,
        String entityType,
        UUID entityId,
        String operation,
        Instant occurredAt
) {

    public static PortalCatalogChangeEvent hierarchyUpserted(String entityType, UUID entityId, Instant occurredAt) {
        return new PortalCatalogChangeEvent("HIERARCHY_UPSERTED", entityType, entityId, "UPSERT", occurredAt);
    }

    public static PortalCatalogChangeEvent productUpserted(UUID productId, Instant occurredAt) {
        return new PortalCatalogChangeEvent("PRODUCT_UPSERTED", "PRODUCT", productId, "UPSERT", occurredAt);
    }

    public static PortalCatalogChangeEvent productSoftDeleted(UUID productId, Instant occurredAt) {
        return new PortalCatalogChangeEvent("PRODUCT_SOFT_DELETED", "PRODUCT", productId, "SOFT_DELETE", occurredAt);
    }
}
