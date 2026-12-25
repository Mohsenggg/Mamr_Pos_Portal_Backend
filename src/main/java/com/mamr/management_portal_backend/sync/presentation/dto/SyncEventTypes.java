package com.mamr.management_portal_backend.sync.presentation.dto;

public final class SyncEventTypes {

    // Active Phase 1 event types
    public static final String PRODUCT_UPSERTED = "PRODUCT_UPSERTED";
    public static final String PRODUCT_SOFT_DELETED = "PRODUCT_SOFT_DELETED";
    public static final String HIERARCHY_UPSERTED = "HIERARCHY_UPSERTED";
    public static final String BRANCH_PRICE_UPDATED = "BRANCH_PRICE_UPDATED";

    // Reserved Phase 2 event types
    public static final String RECEIPT_SAVED = "RECEIPT_SAVED";
    public static final String RECEIPT_VOIDED = "RECEIPT_VOIDED";
    public static final String RECEIPT_RETURNED = "RECEIPT_RETURNED";
    public static final String STOCK_MOVEMENT_POSTED = "STOCK_MOVEMENT_POSTED";
    public static final String PURCHASE_ORDER_UPSERTED = "PURCHASE_ORDER_UPSERTED";
    public static final String GOODS_RECEIPT_POSTED = "GOODS_RECEIPT_POSTED";

    private SyncEventTypes() {
    }
}
