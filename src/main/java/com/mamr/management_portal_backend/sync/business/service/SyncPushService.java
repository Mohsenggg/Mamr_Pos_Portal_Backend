package com.mamr.management_portal_backend.sync.business.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mamr.management_portal_backend.branch.business.security.BranchPrincipal;
import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBrand;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductConversion;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductManufacturer;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductMaterial;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductSupplier;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBarcodeRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBrandRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductCategoryRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductManufacturerRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductSupplierRepository;
import com.mamr.management_portal_backend.common.business.exception.SyncAuthenticationException;
import com.mamr.management_portal_backend.common.business.util.PricingCalculator;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.pricing.persistence.model.BranchProductPrice;
import com.mamr.management_portal_backend.pricing.persistence.repository.BranchProductPriceRepository;
import com.mamr.management_portal_backend.sync.business.event.ChangeLogRecorder;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflict;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflictStatus;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflictType;
import com.mamr.management_portal_backend.sync.persistence.model.SyncInbox;
import com.mamr.management_portal_backend.sync.persistence.model.SyncInboxStatus;
import com.mamr.management_portal_backend.sync.persistence.repository.SyncConflictRepository;
import com.mamr.management_portal_backend.sync.persistence.repository.SyncInboxRepository;
import com.mamr.management_portal_backend.sync.presentation.dto.SyncEventTypes;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.BranchPricePayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.HierarchyPayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.ProductSoftDeletePayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.ProductUpsertPayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncEventRequestDto;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncPushRequestDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncEventResultDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncPushResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class SyncPushService {

    private static final String STATUS_APPLIED = "APPLIED";
    private static final String STATUS_ALREADY_PROCESSED = "ALREADY_PROCESSED";
    private static final String STATUS_CONFLICT_QUARANTINED = "CONFLICT_QUARANTINED";
    private static final String STATUS_REJECTED_PERMANENT = "REJECTED_PERMANENT";
    private static final String STATUS_RETRYABLE_ERROR = "RETRYABLE_ERROR";

    private static final String ERR_UNSUPPORTED_EVENT_TYPE = "UNSUPPORTED_EVENT_TYPE";
    private static final String ERR_INVALID_PAYLOAD = "INVALID_PAYLOAD";
    private static final String ERR_MISSING_DEPENDENCY = "MISSING_DEPENDENCY";
    private static final String ERR_TRANSIENT_ERROR = "TRANSIENT_ERROR";

    private final TransactionTemplate requiresNewTx;
    private final SyncInboxRepository syncInboxRepository;
    private final SyncConflictRepository syncConflictRepository;
    private final BranchRepository branchRepository;
    private final ProductCategoryRepository categoryRepository;
    private final ProductBrandRepository brandRepository;
    private final ProductGroupRepository productGroupRepository;
    private final ProductManufacturerRepository manufacturerRepository;
    private final ProductSupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final BranchProductPriceRepository branchProductPriceRepository;
    private final ChangeLogRecorder changeLogRecorder;
    private final ObjectMapper objectMapper;

    public SyncPushService(PlatformTransactionManager transactionManager, SyncInboxRepository syncInboxRepository,
                           SyncConflictRepository syncConflictRepository, BranchRepository branchRepository,
                           ProductCategoryRepository categoryRepository, ProductBrandRepository brandRepository,
                           ProductGroupRepository productGroupRepository, ProductManufacturerRepository manufacturerRepository,
                           ProductSupplierRepository supplierRepository, ProductRepository productRepository,
                           ProductBarcodeRepository productBarcodeRepository, BranchProductPriceRepository branchProductPriceRepository,
                           ChangeLogRecorder changeLogRecorder, ObjectMapper objectMapper) {
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.syncInboxRepository = syncInboxRepository;
        this.syncConflictRepository = syncConflictRepository;
        this.branchRepository = branchRepository;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.productGroupRepository = productGroupRepository;
        this.manufacturerRepository = manufacturerRepository;
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.productBarcodeRepository = productBarcodeRepository;
        this.branchProductPriceRepository = branchProductPriceRepository;
        this.changeLogRecorder = changeLogRecorder;
        this.objectMapper = objectMapper;
    }

    // Batch entry point (intentionally non-transactional so every event isolates in its own REQUIRES_NEW transaction)

    public SyncPushResponseDto push(BranchPrincipal principal, SyncPushRequestDto request) {
        UUID authenticatedBranchId = principal.getBranchId();
        if (!authenticatedBranchId.equals(request.getBranchId())) {
            throw new SyncAuthenticationException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Request branchId does not match authenticated branch");
        }

        Set<UUID> explicitBranchPriceProductIds = collectExplicitBranchPriceProductIds(authenticatedBranchId, request.getEvents());
        List<SyncEventResultDto> results = new ArrayList<>(request.getEvents().size());

        for (SyncEventRequestDto event : request.getEvents()) {
            SyncEventResultDto result = executeEventIsolated(authenticatedBranchId, event, explicitBranchPriceProductIds);
            results.add(result);
        }

        Instant completedAt = Instant.now();
        try {
            requiresNewTx.executeWithoutResult(status ->
                    branchRepository.updatePushTelemetry(authenticatedBranchId, principal.getAppVersion(), completedAt)
            );
        } catch (RuntimeException ex) {
            log.warn("Failed to update push telemetry for branchId={}: {}", authenticatedBranchId, ex.getMessage());
        }

        logBatchSummary(principal.getBranchCode(), results);

        return SyncPushResponseDto.builder()
                .serverTimeUtc(completedAt)
                .results(results)
                .build();
    }

    private SyncEventResultDto executeEventIsolated(UUID branchId, SyncEventRequestDto event, Set<UUID> explicitBranchPriceProductIds) {
        try {
            return requiresNewTx.execute(status -> processEventInTransaction(branchId, event, explicitBranchPriceProductIds));
        } catch (DataIntegrityViolationException ex) {
            return handleDataIntegrityFailure(branchId, event, ex);
        } catch (RuntimeException ex) {
            log.error("Transient failure processing sync eventId={} branchId={} type={}",
                    event.getEventId(), branchId, event.getEventType(), ex);
            return retryableErrorResult(event.getEventId(), "Temporary server error while processing event; safe to retry");
        }
    }

    private SyncEventResultDto handleDataIntegrityFailure(UUID branchId, SyncEventRequestDto event, DataIntegrityViolationException ex) {
        String raw = ex.getMostSpecificCause() != null && ex.getMostSpecificCause().getMessage() != null
                ? ex.getMostSpecificCause().getMessage().toLowerCase()
                : "";

        if (raw.contains("sync_inbox_pkey") || raw.contains("sync_inbox")) {
            return SyncEventResultDto.builder()
                    .eventId(event.getEventId())
                    .status(STATUS_ALREADY_PROCESSED)
                    .message("Duplicate event already processed")
                    .build();
        }

        SyncConflictType conflictType = resolveConcurrentConflictType(raw);
        if (conflictType != null) {
            String message = conflictType == SyncConflictType.DUPLICATE_BARCODE
                    ? "Concurrent barcode collision detected with another active product"
                    : "Concurrent unique key collision detected with another active record";
            try {
                return requiresNewTx.execute(status -> {
                    if (syncInboxRepository.existsById(event.getEventId())) {
                        return SyncEventResultDto.builder()
                                .eventId(event.getEventId())
                                .status(STATUS_ALREADY_PROCESSED)
                                .message("Duplicate event already processed")
                                .build();
                    }
                    return quarantineConflict(branchId, event, conflictType, event.getAggregateId().toString(), message);
                });
            } catch (RuntimeException quarantineEx) {
                log.error("Failed to quarantine concurrent conflict for eventId={} branchId={}", event.getEventId(), branchId, quarantineEx);
                return retryableErrorResult(event.getEventId(), "Temporary error while quarantining conflict; safe to retry");
            }
        }

        log.warn("Data integrity violation processing sync eventId={} branchId={} type={}: {}",
                event.getEventId(), branchId, event.getEventType(), raw);
        return retryableErrorResult(event.getEventId(), "Temporary data integrity error; safe to retry");
    }

    private SyncConflictType resolveConcurrentConflictType(String lowerConstraintMessage) {
        if (lowerConstraintMessage.contains("uq_product_barcodes_barcode_active")) {
            return SyncConflictType.DUPLICATE_BARCODE;
        }
        if (lowerConstraintMessage.contains("uq_products_code_active")
                || lowerConstraintMessage.contains("uq_product_categories_")
                || lowerConstraintMessage.contains("uq_product_brands_")
                || lowerConstraintMessage.contains("uq_product_groups_")
                || lowerConstraintMessage.contains("uq_product_manufacturers_")
                || lowerConstraintMessage.contains("uq_product_suppliers_")) {
            return SyncConflictType.DUPLICATE_LOOKUP_KEY;
        }
        return null;
    }

    private SyncEventResultDto retryableErrorResult(UUID eventId, String message) {
        return SyncEventResultDto.builder()
                .eventId(eventId)
                .status(STATUS_RETRYABLE_ERROR)
                .errorCode(ERR_TRANSIENT_ERROR)
                .message(message)
                .build();
    }

    private void logBatchSummary(String branchCode, List<SyncEventResultDto> results) {
        int applied = 0;
        int alreadyProcessed = 0;
        int quarantined = 0;
        int rejected = 0;
        int retryable = 0;
        for (SyncEventResultDto result : results) {
            if (result == null || result.getStatus() == null) {
                continue;
            }
            switch (result.getStatus()) {
                case STATUS_APPLIED -> applied++;
                case STATUS_ALREADY_PROCESSED -> alreadyProcessed++;
                case STATUS_CONFLICT_QUARANTINED -> quarantined++;
                case STATUS_REJECTED_PERMANENT -> rejected++;
                case STATUS_RETRYABLE_ERROR -> retryable++;
                default -> { }
            }
        }
        log.info("Sync push batch processed branch={} total={} applied={} alreadyProcessed={} quarantined={} rejected={} retryable={}",
                branchCode, results.size(), applied, alreadyProcessed, quarantined, rejected, retryable);
    }

    // Per-event dispatcher

    private SyncEventResultDto processEventInTransaction(UUID branchId, SyncEventRequestDto event, Set<UUID> explicitBranchPriceProductIds) {
        // Step A: Idempotency check against sync_inbox
        if (syncInboxRepository.existsById(event.getEventId())) {
            return SyncEventResultDto.builder()
                    .eventId(event.getEventId())
                    .status(STATUS_ALREADY_PROCESSED)
                    .message("Duplicate event already processed")
                    .build();
        }

        // Step B: Event type & origin branch check
        String eventType = event.getEventType().trim().toUpperCase();
        if (!isSupportedPhase1EventType(eventType)) {
            return rejectPermanent(branchId, event, ERR_UNSUPPORTED_EVENT_TYPE, "Unsupported or reserved event type: " + event.getEventType());
        }
        if (!branchId.equals(event.getOriginBranchId())) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "originBranchId must match authenticated branchId");
        }

        return switch (eventType) {
            case SyncEventTypes.HIERARCHY_UPSERTED -> handleHierarchyUpserted(branchId, event);
            case SyncEventTypes.PRODUCT_UPSERTED -> handleProductUpserted(branchId, event, explicitBranchPriceProductIds);
            case SyncEventTypes.PRODUCT_SOFT_DELETED -> handleProductSoftDeleted(branchId, event);
            case SyncEventTypes.BRANCH_PRICE_UPDATED -> handleBranchPriceUpdated(branchId, event);
            default -> rejectPermanent(branchId, event, ERR_UNSUPPORTED_EVENT_TYPE, "Unsupported event type: " + event.getEventType());
        };
    }

    // HIERARCHY_UPSERTED handler

    private SyncEventResultDto handleHierarchyUpserted(UUID branchId, SyncEventRequestDto event) {
        HierarchyPayloadDto payload = parsePayload(event.getPayload(), HierarchyPayloadDto.class);
        if (payload == null || payload.getId() == null || !payload.getId().equals(event.getAggregateId())) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Hierarchy payload id must match aggregateId");
        }
        if (payload.getName() == null || payload.getName().isBlank()) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Hierarchy name is required");
        }

        String aggregateType = event.getAggregateType().trim().toUpperCase();
        String trimmedName = payload.getName().trim();
        String normalizedCode = normalizeNullable(payload.getCode());
        Instant updatedAt = payload.getUpdatedAt() != null ? payload.getUpdatedAt() : event.getOccurredAtUtc();

        return switch (aggregateType) {
            case "CATEGORY" -> upsertCategory(branchId, event, payload, trimmedName, normalizedCode, updatedAt);
            case "BRAND" -> upsertBrand(branchId, event, payload, trimmedName, normalizedCode, updatedAt);
            case "PRODUCT_GROUP" -> upsertProductGroup(branchId, event, payload, trimmedName, normalizedCode, updatedAt);
            case "MANUFACTURER" -> upsertManufacturer(branchId, event, payload, trimmedName, updatedAt);
            case "SUPPLIER" -> upsertSupplier(branchId, event, payload, trimmedName, updatedAt);
            default -> rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Unsupported hierarchy aggregateType: " + event.getAggregateType());
        };
    }

    private SyncEventResultDto upsertCategory(UUID branchId, SyncEventRequestDto event, HierarchyPayloadDto payload,
                                              String name, String code, Instant updatedAt) {
        if (payload.getDeletedAt() == null) {
            if (categoryRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(name, payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, name, "Category name already exists: " + name);
            }
            if (code != null && categoryRepository.existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(code, payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, code, "Category code already exists: " + code);
            }
        }

        ProductCategory entity = categoryRepository.findById(payload.getId()).orElseGet(() -> ProductCategory.builder().id(payload.getId()).build());
        entity.setName(name);
        entity.setCode(code);
        entity.setUpdatedAt(updatedAt);
        entity.setDeletedAt(payload.getDeletedAt());
        categoryRepository.saveAndFlush(entity);

        return recordAppliedHierarchy(branchId, event, "CATEGORY", entity.getId(), updatedAt);
    }

    private SyncEventResultDto upsertBrand(UUID branchId, SyncEventRequestDto event, HierarchyPayloadDto payload,
                                           String name, String code, Instant updatedAt) {
        if (payload.getCategoryId() == null) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Brand categoryId is required");
        }
        if (code == null) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Brand code is required");
        }
        ProductCategory category = categoryRepository.findById(payload.getCategoryId()).orElse(null);
        if (category == null) {
            return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing category dependency: " + payload.getCategoryId());
        }

        if (payload.getDeletedAt() == null) {
            if (brandRepository.existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(code, payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, code, "Brand code already exists: " + code);
            }
            if (brandRepository.existsByNameIgnoreCaseAndCategoryIdAndDeletedAtIsNullAndIdNot(name, category.getId(), payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, name, "Brand name already exists in category: " + name);
            }
        }

        ProductBrand entity = brandRepository.findById(payload.getId()).orElseGet(() -> ProductBrand.builder().id(payload.getId()).build());
        entity.setCategory(category);
        entity.setName(name);
        entity.setCode(code);
        entity.setUpdatedAt(updatedAt);
        entity.setDeletedAt(payload.getDeletedAt());
        brandRepository.saveAndFlush(entity);

        return recordAppliedHierarchy(branchId, event, "BRAND", entity.getId(), updatedAt);
    }

    private SyncEventResultDto upsertProductGroup(UUID branchId, SyncEventRequestDto event, HierarchyPayloadDto payload,
                                                  String name, String code, Instant updatedAt) {
        if (code == null) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Product group code is required");
        }
        ProductCategory category = null;
        if (payload.getCategoryId() != null) {
            category = categoryRepository.findById(payload.getCategoryId()).orElse(null);
            if (category == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing category dependency: " + payload.getCategoryId());
            }
        }
        ProductBrand brand = null;
        if (payload.getBrandId() != null) {
            brand = brandRepository.findById(payload.getBrandId()).orElse(null);
            if (brand == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing brand dependency: " + payload.getBrandId());
            }
            if (category == null) {
                category = brand.getCategory();
            }
        }

        if (payload.getDeletedAt() == null) {
            if (productGroupRepository.existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(code, payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, code, "Product group code already exists: " + code);
            }
            boolean duplicateName = false;
            if (brand != null) {
                duplicateName = productGroupRepository.existsByNameIgnoreCaseAndBrandIdAndDeletedAtIsNullAndIdNot(name, brand.getId(), payload.getId());
            } else if (category != null) {
                duplicateName = productGroupRepository.existsByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNullAndIdNot(name, category.getId(), payload.getId());
            }
            if (duplicateName) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, name, "Product group name already exists in parent scope: " + name);
            }
        }

        ProductGroup entity = productGroupRepository.findById(payload.getId()).orElseGet(() -> ProductGroup.builder().id(payload.getId()).build());
        entity.setCategory(category);
        entity.setBrand(brand);
        entity.setName(name);
        entity.setCode(code);
        entity.setPriceUnified(Boolean.TRUE.equals(payload.getIsPriceUnified()));
        entity.setUpdatedAt(updatedAt);
        entity.setDeletedAt(payload.getDeletedAt());
        productGroupRepository.saveAndFlush(entity);

        return recordAppliedHierarchy(branchId, event, "PRODUCT_GROUP", entity.getId(), updatedAt);
    }

    private SyncEventResultDto upsertManufacturer(UUID branchId, SyncEventRequestDto event, HierarchyPayloadDto payload, String name, Instant updatedAt) {
        if (payload.getDeletedAt() == null && manufacturerRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(name, payload.getId())) {
            return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, name, "Manufacturer name already exists: " + name);
        }

        ProductManufacturer entity = manufacturerRepository.findById(payload.getId()).orElseGet(() -> ProductManufacturer.builder().id(payload.getId()).build());
        entity.setName(name);
        entity.setUpdatedAt(updatedAt);
        entity.setDeletedAt(payload.getDeletedAt());
        manufacturerRepository.saveAndFlush(entity);

        return recordAppliedHierarchy(branchId, event, "MANUFACTURER", entity.getId(), updatedAt);
    }

    private SyncEventResultDto upsertSupplier(UUID branchId, SyncEventRequestDto event, HierarchyPayloadDto payload, String name, Instant updatedAt) {
        if (payload.getDeletedAt() == null && supplierRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(name, payload.getId())) {
            return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, name, "Supplier name already exists: " + name);
        }

        ProductSupplier entity = supplierRepository.findById(payload.getId()).orElseGet(() -> ProductSupplier.builder().id(payload.getId()).build());
        entity.setName(name);
        entity.setUpdatedAt(updatedAt);
        entity.setDeletedAt(payload.getDeletedAt());
        supplierRepository.saveAndFlush(entity);

        return recordAppliedHierarchy(branchId, event, "SUPPLIER", entity.getId(), updatedAt);
    }

    private SyncEventResultDto recordAppliedHierarchy(UUID branchId, SyncEventRequestDto event, String entityType, UUID entityId, Instant occurredAt) {
        recordInbox(branchId, event, SyncInboxStatus.APPLIED);
        HierarchyPayloadDto canonical = changeLogRecorder.buildHierarchyPayload(event.getOriginBranchId(), entityType, entityId);
        Long syncVersion = changeLogRecorder.appendChangeLog(entityType, entityId, "UPSERT", null, canonical, occurredAt);
        return appliedResult(event.getEventId(), syncVersion);
    }

    // PRODUCT_UPSERTED handler

    private SyncEventResultDto handleProductUpserted(UUID branchId, SyncEventRequestDto event, Set<UUID> explicitBranchPriceProductIds) {
        ProductUpsertPayloadDto payload = parsePayload(event.getPayload(), ProductUpsertPayloadDto.class);
        if (payload == null || payload.getId() == null || !payload.getId().equals(event.getAggregateId())) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Product payload id must match aggregateId");
        }
        if (payload.getName() == null || payload.getName().isBlank()) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Product name is required");
        }
        if (payload.getBaseBuyingPrice() != null && payload.getBaseBuyingPrice().compareTo(BigDecimal.ZERO) < 0) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "baseBuyingPrice must be non-negative");
        }
        if (payload.getBaseSellingPrice() != null && payload.getBaseSellingPrice().compareTo(BigDecimal.ZERO) < 0) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "baseSellingPrice must be non-negative");
        }

        ProductType productType;
        ProductStatus productStatus;
        try {
            productType = payload.getType() != null ? ProductType.fromValue(payload.getType()) : ProductType.INVENTORY;
            productStatus = payload.getStatus() != null ? ProductStatus.fromValue(payload.getStatus()) : ProductStatus.ACTIVE;
        } catch (IllegalArgumentException ex) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, ex.getMessage());
        }

        // Verify dependencies
        ProductCategory category = null;
        if (payload.getCategoryId() != null) {
            category = categoryRepository.findById(payload.getCategoryId()).orElse(null);
            if (category == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing category dependency: " + payload.getCategoryId());
            }
        }
        ProductGroup productGroup = null;
        if (payload.getProductGroupId() != null) {
            productGroup = productGroupRepository.findById(payload.getProductGroupId()).orElse(null);
            if (productGroup == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing productGroup dependency: " + payload.getProductGroupId());
            }
        }
        ProductManufacturer manufacturer = null;
        if (payload.getManufacturerId() != null) {
            manufacturer = manufacturerRepository.findById(payload.getManufacturerId()).orElse(null);
            if (manufacturer == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing manufacturer dependency: " + payload.getManufacturerId());
            }
        }

        List<ProductSupplier> suppliers = new ArrayList<>();
        if (payload.getSupplierIds() != null) {
            for (UUID supplierId : payload.getSupplierIds().stream().distinct().toList()) {
                ProductSupplier supplier = supplierRepository.findById(supplierId).orElse(null);
                if (supplier == null) {
                    return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing supplier dependency: " + supplierId);
                }
                suppliers.add(supplier);
            }
        }

        List<ProductUpsertPayloadDto.ConversionPayloadDto> conversionInputs = payload.getConversions() != null ? payload.getConversions() : List.of();
        Map<UUID, Product> conversionParents = new HashMap<>();
        for (ProductUpsertPayloadDto.ConversionPayloadDto conv : conversionInputs) {
            if (conv.getParentProductId() == null || conv.getParentQuantity() <= 0 || conv.getChildQuantity() <= 0) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Invalid product conversion entry");
            }
            if (conv.getParentProductId().equals(payload.getId())) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Product cannot convert from itself");
            }
            if (conv.getChildProductId() != null && !conv.getChildProductId().equals(payload.getId())) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Conversion childProductId must match product id");
            }
            Product parent = productRepository.findById(conv.getParentProductId()).orElse(null);
            if (parent == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing conversion parent product: " + conv.getParentProductId());
            }
            conversionParents.put(parent.getId(), parent);
        }

        List<ProductUpsertPayloadDto.MaterialPayloadDto> materialInputs = payload.getMaterials() != null ? payload.getMaterials() : List.of();
        Map<UUID, Product> materialProducts = new HashMap<>();
        for (ProductUpsertPayloadDto.MaterialPayloadDto mat : materialInputs) {
            if (mat.getMaterialProductId() == null || mat.getQuantity() == null || mat.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Invalid product material entry");
            }
            if (mat.getMaterialProductId().equals(payload.getId())) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Product cannot reference itself as material");
            }
            Product materialProduct = productRepository.findById(mat.getMaterialProductId()).orElse(null);
            if (materialProduct == null) {
                return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing material product: " + mat.getMaterialProductId());
            }
            materialProducts.put(materialProduct.getId(), materialProduct);
        }

        // Validate barcodes list and check active collisions
        List<ProductUpsertPayloadDto.BarcodePayloadDto> incomingBarcodes = payload.getBarcodes() != null ? payload.getBarcodes() : List.of();
        Set<String> seenActiveBarcodes = new HashSet<>();
        for (ProductUpsertPayloadDto.BarcodePayloadDto b : incomingBarcodes) {
            if (b.getDeletedAt() != null) {
                continue;
            }
            if (b.getBarcode() == null || b.getBarcode().isBlank()) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Active barcode value must not be blank");
            }
            String trimmedBarcode = b.getBarcode().trim();
            if (!seenActiveBarcodes.add(trimmedBarcode)) {
                return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Duplicate active barcode in payload: " + trimmedBarcode);
            }
            ProductBarcode colliding = productBarcodeRepository.findActiveByBarcode(trimmedBarcode).orElse(null);
            if (colliding != null && !colliding.getProduct().getId().equals(payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_BARCODE, trimmedBarcode,
                        "Barcode " + trimmedBarcode + " is already assigned to another active product");
            }
        }

        // Check active product code collision
        String normalizedCode = normalizeNullable(payload.getCode());
        if (payload.getDeletedAt() == null && normalizedCode != null) {
            Product collidingCode = productRepository.findByCodeIgnoreCaseAndDeletedAtIsNull(normalizedCode).orElse(null);
            if (collidingCode != null && !collidingCode.getId().equals(payload.getId())) {
                return quarantineConflict(branchId, event, SyncConflictType.DUPLICATE_LOOKUP_KEY, normalizedCode,
                        "Product code " + normalizedCode + " is already assigned to another active product");
            }
        }

        // Check optimistic revision
        Product existing = productRepository.findById(payload.getId()).orElse(null);
        long incomingRevision = payload.getCatalogRevision() != null ? payload.getCatalogRevision() : 1L;
        if (existing != null && incomingRevision < existing.getCatalogRevision() && event.getOccurredAtUtc().isBefore(existing.getUpdatedAt())) {
            return quarantineConflict(branchId, event, SyncConflictType.STALE_REVISION, payload.getId().toString(),
                    "Incoming catalogRevision " + incomingRevision + " is older than central revision " + existing.getCatalogRevision());
        }

        // Apply upsert and handle branch buying-price edit cascade on this product only
        Instant incomingUpdatedAt = payload.getUpdatedAt() != null ? payload.getUpdatedAt() : event.getOccurredAtUtc();
        BigDecimal incomingBuying = PricingCalculator.normalizeMoney(payload.getBaseBuyingPrice());
        BigDecimal incomingSelling = PricingCalculator.normalizeMoney(payload.getBaseSellingPrice());
        boolean buyingPriceChanged = existing != null && incomingBuying.compareTo(PricingCalculator.normalizeMoney(existing.getBaseBuyingPrice())) != 0;

        long nextRevision;
        if (buyingPriceChanged) {
            nextRevision = Math.max(existing.getCatalogRevision(), incomingRevision) + 1L;
        } else if (existing != null) {
            nextRevision = Math.max(existing.getCatalogRevision() + 1L, incomingRevision);
        } else {
            nextRevision = Math.max(1L, incomingRevision);
        }

        Product product = existing != null ? existing : Product.builder().id(payload.getId()).build();
        product.setCode(normalizedCode);
        product.setName(payload.getName().trim());
        product.setType(productType);
        product.setStatus(productStatus);
        product.setCategory(category);
        product.setProductGroup(productGroup);
        product.setManufacturer(manufacturer);
        product.setBaseBuyingPrice(incomingBuying);

        BigDecimal preservedExistingMarkup = existing != null && existing.getExpectedMarkupPercentage() != null
                ? PricingCalculator.normalizeMoney(existing.getExpectedMarkupPercentage())
                : PricingCalculator.ZERO_MONEY;

        if (buyingPriceChanged) {
            product.setBaseSellingPrice(PricingCalculator.recalculateSellingPrice(incomingBuying, preservedExistingMarkup));
            product.setExpectedMarkupPercentage(preservedExistingMarkup);
        } else {
            product.setBaseSellingPrice(incomingSelling);
            BigDecimal markup = payload.getExpectedMarkupPercentage() != null
                    ? PricingCalculator.normalizeMoney(payload.getExpectedMarkupPercentage())
                    : PricingCalculator.calculateMarkupPercentage(incomingBuying, incomingSelling);
            product.setExpectedMarkupPercentage(markup);
        }

        product.setMinStockLevel(PricingCalculator.normalizeNullableQuantity(payload.getMinStockLevel()));
        product.setMaxStockLevel(PricingCalculator.normalizeNullableQuantity(payload.getMaxStockLevel()));
        product.setImageUrl(normalizeNullable(payload.getImageUrl()));
        product.setCatalogRevision(nextRevision);
        if (product.getCreatedAt() == null) {
            product.setCreatedAt(payload.getCreatedAt() != null ? payload.getCreatedAt() : incomingUpdatedAt);
        }
        product.setUpdatedAt(incomingUpdatedAt);
        product.setDeletedAt(payload.getDeletedAt());

        product.getSuppliers().clear();
        product.getSuppliers().addAll(suppliers);

        product.getConversions().clear();
        for (ProductUpsertPayloadDto.ConversionPayloadDto conv : conversionInputs) {
            product.getConversions().add(ProductConversion.builder()
                    .id(conv.getId() != null ? conv.getId() : UuidV7Generator.next())
                    .parentProduct(conversionParents.get(conv.getParentProductId()))
                    .childProduct(product)
                    .parentQuantity(conv.getParentQuantity())
                    .childQuantity(conv.getChildQuantity())
                    .isDefault(conv.isDefault())
                    .build());
        }

        product.getMaterials().clear();
        for (ProductUpsertPayloadDto.MaterialPayloadDto mat : materialInputs) {
            product.getMaterials().add(ProductMaterial.builder()
                    .id(mat.getId() != null ? mat.getId() : UuidV7Generator.next())
                    .product(product)
                    .materialProduct(materialProducts.get(mat.getMaterialProductId()))
                    .quantity(PricingCalculator.normalizeQuantity(mat.getQuantity()))
                    .build());
        }

        Product savedProduct = productRepository.saveAndFlush(product);
        reconcileProductBarcodes(savedProduct, incomingBarcodes, incomingUpdatedAt);

        recordInbox(branchId, event, SyncInboxStatus.APPLIED);

        ProductUpsertPayloadDto canonicalProductPayload = changeLogRecorder.buildProductUpsertPayload(event.getOriginBranchId(), savedProduct.getId());
        Long assignedSyncVersion = changeLogRecorder.appendChangeLog("PRODUCT", savedProduct.getId(), "UPSERT", null, canonicalProductPayload, incomingUpdatedAt);

        // Cascade baseBuyingPrice change to active custom branch prices for this product only
        if (buyingPriceChanged) {
            recalculateCustomBranchPricesForPushedBuyingChange(savedProduct, incomingBuying, preservedExistingMarkup, branchId, explicitBranchPriceProductIds, event.getOccurredAtUtc());
        }

        return appliedResult(event.getEventId(), assignedSyncVersion);
    }

    private void reconcileProductBarcodes(Product product, List<ProductUpsertPayloadDto.BarcodePayloadDto> incomingBarcodes, Instant updatedAt) {
        List<ProductBarcode> existingActive = productBarcodeRepository.findActiveByProductId(product.getId());
        Map<String, ProductBarcode> activeByValue = new HashMap<>();
        for (ProductBarcode pb : existingActive) {
            activeByValue.put(pb.getBarcode(), pb);
        }

        Set<String> incomingActiveValues = new HashSet<>();
        for (ProductUpsertPayloadDto.BarcodePayloadDto b : incomingBarcodes) {
            if (b.getDeletedAt() == null && b.getBarcode() != null && !b.getBarcode().isBlank()) {
                incomingActiveValues.add(b.getBarcode().trim());
            }
        }

        // Soft-delete omitted active barcodes and flush before inserting or reactivating incoming barcodes
        boolean softDeletedAny = false;
        for (ProductBarcode pb : existingActive) {
            if (!incomingActiveValues.contains(pb.getBarcode())) {
                pb.setDeletedAt(updatedAt);
                pb.setPrimary(false);
                pb.setUpdatedAt(updatedAt);
                productBarcodeRepository.save(pb);
                softDeletedAny = true;
            }
        }
        if (softDeletedAny) {
            productBarcodeRepository.flush();
        }

        boolean hasIncomingPrimary = incomingBarcodes.stream()
                .anyMatch(b -> b.getDeletedAt() == null && b.getBarcode() != null && !b.getBarcode().isBlank() && b.isPrimary());
        boolean assignedFallbackPrimary = false;

        for (ProductUpsertPayloadDto.BarcodePayloadDto b : incomingBarcodes) {
            if (b.getDeletedAt() != null) {
                continue;
            }
            String value = b.getBarcode().trim();
            Instant bUpdatedAt = b.getUpdatedAt() != null ? b.getUpdatedAt() : updatedAt;
            boolean effectivePrimary = b.isPrimary();
            if (!hasIncomingPrimary && !assignedFallbackPrimary) {
                effectivePrimary = true;
                assignedFallbackPrimary = true;
            }
            ProductBarcode existing = activeByValue.get(value);
            if (existing != null) {
                existing.setPrimary(effectivePrimary);
                existing.setUpdatedAt(bUpdatedAt);
                productBarcodeRepository.save(existing);
                continue;
            }

            ProductBarcode byId = b.getId() != null ? productBarcodeRepository.findById(b.getId()).orElse(null) : null;
            if (byId != null && byId.getProduct().getId().equals(product.getId())) {
                byId.setBarcode(value);
                byId.setPrimary(effectivePrimary);
                byId.setUpdatedAt(bUpdatedAt);
                byId.setDeletedAt(null);
                productBarcodeRepository.save(byId);
            } else {
                UUID newId = (b.getId() != null && byId == null) ? b.getId() : UuidV7Generator.next();
                productBarcodeRepository.save(ProductBarcode.builder()
                        .id(newId)
                        .product(product)
                        .barcode(value)
                        .isPrimary(effectivePrimary)
                        .updatedAt(bUpdatedAt)
                        .deletedAt(null)
                        .build());
            }
        }
        productBarcodeRepository.flush();
    }

    private void recalculateCustomBranchPricesForPushedBuyingChange(Product product, BigDecimal newBuyingPrice, BigDecimal fallbackMarkup,
                                                                    UUID originBranchId, Set<UUID> explicitBranchPriceProductIds, Instant occurredAt) {
        List<BranchProductPrice> activeOverrides = branchProductPriceRepository.findActiveByProductId(product.getId());
        for (BranchProductPrice bpp : activeOverrides) {
            UUID targetBranchId = bpp.getBranch().getId();
            if (targetBranchId.equals(originBranchId) && explicitBranchPriceProductIds.contains(product.getId())) {
                continue;
            }
            BigDecimal markup = bpp.getExpectedMarkupPercentage() != null ? bpp.getExpectedMarkupPercentage() : fallbackMarkup;
            bpp.setSellingPrice(PricingCalculator.recalculateSellingPrice(newBuyingPrice, markup));
            bpp.setPriceVersion(bpp.getPriceVersion() + 1L);
            bpp.setUpdatedAt(occurredAt);
            BranchProductPrice savedBpp = branchProductPriceRepository.saveAndFlush(bpp);

            BranchPricePayloadDto payloadDto = changeLogRecorder.buildBranchPricePayload(null, savedBpp);
            changeLogRecorder.appendChangeLog("BRANCH_PRICE", savedBpp.getId(), "UPSERT", targetBranchId, payloadDto, occurredAt);
        }
    }

    // PRODUCT_SOFT_DELETED handler

    private SyncEventResultDto handleProductSoftDeleted(UUID branchId, SyncEventRequestDto event) {
        ProductSoftDeletePayloadDto payload = parsePayload(event.getPayload(), ProductSoftDeletePayloadDto.class);
        if (payload == null || payload.getProductId() == null || !payload.getProductId().equals(event.getAggregateId())) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "Product soft-delete productId must match aggregateId");
        }

        Product existing = productRepository.findById(payload.getProductId()).orElse(null);
        if (existing == null) {
            return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing product for soft delete: " + payload.getProductId());
        }

        long incomingRevision = payload.getCatalogRevision() != null ? payload.getCatalogRevision() : 1L;
        if (incomingRevision < existing.getCatalogRevision() && event.getOccurredAtUtc().isBefore(existing.getUpdatedAt())) {
            return quarantineConflict(branchId, event, SyncConflictType.STALE_REVISION, existing.getId().toString(),
                    "Incoming soft-delete revision " + incomingRevision + " is older than central revision " + existing.getCatalogRevision());
        }

        Instant deletedAt = payload.getDeletedAt() != null ? payload.getDeletedAt() : event.getOccurredAtUtc();
        Instant updatedAt = payload.getUpdatedAt() != null ? payload.getUpdatedAt() : deletedAt;

        existing.setDeletedAt(deletedAt);
        existing.setStatus(ProductStatus.DELETED);
        existing.setCatalogRevision(Math.max(existing.getCatalogRevision() + 1L, incomingRevision));
        existing.setUpdatedAt(updatedAt);

        for (ProductBarcode pb : productBarcodeRepository.findActiveByProductId(existing.getId())) {
            pb.setDeletedAt(deletedAt);
            pb.setPrimary(false);
            pb.setUpdatedAt(updatedAt);
            productBarcodeRepository.save(pb);
        }
        productRepository.saveAndFlush(existing);

        recordInbox(branchId, event, SyncInboxStatus.APPLIED);

        ProductSoftDeletePayloadDto canonicalPayload = changeLogRecorder.buildProductSoftDeletePayload(event.getOriginBranchId(), existing.getId());
        Long assignedSyncVersion = changeLogRecorder.appendChangeLog("PRODUCT", existing.getId(), "SOFT_DELETE", null, canonicalPayload, updatedAt);
        return appliedResult(event.getEventId(), assignedSyncVersion);
    }

    // BRANCH_PRICE_UPDATED handler

    private SyncEventResultDto handleBranchPriceUpdated(UUID branchId, SyncEventRequestDto event) {
        BranchPricePayloadDto payload = parsePayload(event.getPayload(), BranchPricePayloadDto.class);
        if (payload == null || payload.getBranchId() == null || payload.getProductId() == null) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "branchId and productId are required in BRANCH_PRICE_UPDATED payload");
        }
        if (!branchId.equals(payload.getBranchId())) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "BRANCH_PRICE_UPDATED payload branchId must match authenticated branch");
        }
        if (payload.getSellingPrice() == null || payload.getSellingPrice().compareTo(BigDecimal.ZERO) < 0) {
            return rejectPermanent(branchId, event, ERR_INVALID_PAYLOAD, "sellingPrice must be non-negative");
        }

        Product product = productRepository.findById(payload.getProductId()).orElse(null);
        if (product == null) {
            return rejectPermanent(branchId, event, ERR_MISSING_DEPENDENCY, "Missing product dependency: " + payload.getProductId());
        }

        BranchProductPrice existing = branchProductPriceRepository.findByBranchIdAndProductId(branchId, product.getId()).orElse(null);
        if (existing != null && event.getOccurredAtUtc().isBefore(existing.getUpdatedAt())) {
            return quarantineConflict(branchId, event, SyncConflictType.STALE_PRICE_REVISION, branchId + ":" + product.getId(),
                    "Incoming branch price timestamp is older than central price updatedAt");
        }

        BigDecimal normalizedSelling = PricingCalculator.normalizeMoney(payload.getSellingPrice());
        BigDecimal normalizedMarkup = payload.getExpectedMarkupPercentage() != null
                ? PricingCalculator.normalizeMoney(payload.getExpectedMarkupPercentage())
                : PricingCalculator.calculateMarkupPercentage(product.getBaseBuyingPrice(), normalizedSelling);
        long incomingPriceVersion = payload.getPriceVersion() != null ? payload.getPriceVersion() : 1L;
        long nextPriceVersion = existing != null ? Math.max(existing.getPriceVersion() + 1L, incomingPriceVersion) : Math.max(1L, incomingPriceVersion);

        BranchProductPrice saved;
        if (existing == null) {
            Branch branchRef = branchRepository.getReferenceById(branchId);
            UUID newId = (payload.getId() != null && !branchProductPriceRepository.existsById(payload.getId())) ? payload.getId() : UuidV7Generator.next();
            saved = branchProductPriceRepository.saveAndFlush(BranchProductPrice.builder()
                    .id(newId)
                    .branch(branchRef)
                    .product(product)
                    .sellingPrice(normalizedSelling)
                    .expectedMarkupPercentage(normalizedMarkup)
                    .priceVersion(nextPriceVersion)
                    .updatedAt(event.getOccurredAtUtc())
                    .deletedAt(payload.getDeletedAt())
                    .build());
        } else {
            existing.setSellingPrice(normalizedSelling);
            existing.setExpectedMarkupPercentage(normalizedMarkup);
            existing.setPriceVersion(nextPriceVersion);
            existing.setUpdatedAt(event.getOccurredAtUtc());
            existing.setDeletedAt(payload.getDeletedAt());
            saved = branchProductPriceRepository.saveAndFlush(existing);
        }

        recordInbox(branchId, event, SyncInboxStatus.APPLIED);

        String operation = saved.getDeletedAt() != null ? "SOFT_DELETE" : "UPSERT";
        BranchPricePayloadDto canonicalPayload = changeLogRecorder.buildBranchPricePayload(event.getOriginBranchId(), saved);
        Long assignedSyncVersion = changeLogRecorder.appendChangeLog("BRANCH_PRICE", saved.getId(), operation, branchId, canonicalPayload, event.getOccurredAtUtc());
        return appliedResult(event.getEventId(), assignedSyncVersion);
    }

    // Inbox, conflict quarantine, and helper utilities

    private void recordInbox(UUID branchId, SyncEventRequestDto event, SyncInboxStatus status) {
        syncInboxRepository.saveAndFlush(SyncInbox.builder()
                .eventId(event.getEventId())
                .branchId(branchId)
                .eventType(event.getEventType().trim().toUpperCase())
                .status(status)
                .receivedAt(Instant.now())
                .build());
    }

    private SyncEventResultDto quarantineConflict(UUID branchId, SyncEventRequestDto event, SyncConflictType conflictType, String conflictKey, String message) {
        recordInbox(branchId, event, SyncInboxStatus.CONFLICT_QUARANTINED);
        syncConflictRepository.saveAndFlush(SyncConflict.builder()
                .id(UuidV7Generator.next())
                .eventId(event.getEventId())
                .branch(branchRepository.getReferenceById(branchId))
                .entityType(event.getAggregateType().trim().toUpperCase())
                .entityId(event.getAggregateId())
                .conflictType(conflictType)
                .conflictKey(conflictKey)
                .payload(event.getPayload())
                .status(SyncConflictStatus.OPEN)
                .createdAt(Instant.now())
                .build());
        log.info("Quarantined sync eventId={} branchId={} type={} key={}", event.getEventId(), branchId, conflictType, conflictKey);
        return SyncEventResultDto.builder()
                .eventId(event.getEventId())
                .status(STATUS_CONFLICT_QUARANTINED)
                .errorCode(conflictType.name())
                .message(message)
                .build();
    }

    private SyncEventResultDto rejectPermanent(UUID branchId, SyncEventRequestDto event, String errorCode, String message) {
        recordInbox(branchId, event, SyncInboxStatus.REJECTED_PERMANENT);
        log.warn("Rejected sync eventId={} branchId={} errorCode={} message={}", event.getEventId(), branchId, errorCode, message);
        return SyncEventResultDto.builder()
                .eventId(event.getEventId())
                .status(STATUS_REJECTED_PERMANENT)
                .errorCode(errorCode)
                .message(message)
                .build();
    }

    private SyncEventResultDto appliedResult(UUID eventId, Long assignedSyncVersion) {
        return SyncEventResultDto.builder()
                .eventId(eventId)
                .status(STATUS_APPLIED)
                .assignedSyncVersion(assignedSyncVersion)
                .build();
    }

    private boolean isSupportedPhase1EventType(String eventType) {
        return SyncEventTypes.HIERARCHY_UPSERTED.equals(eventType)
                || SyncEventTypes.PRODUCT_UPSERTED.equals(eventType)
                || SyncEventTypes.PRODUCT_SOFT_DELETED.equals(eventType)
                || SyncEventTypes.BRANCH_PRICE_UPDATED.equals(eventType);
    }

    private Set<UUID> collectExplicitBranchPriceProductIds(UUID branchId, List<SyncEventRequestDto> events) {
        Set<UUID> productIds = new HashSet<>();
        for (SyncEventRequestDto event : events) {
            if (!SyncEventTypes.BRANCH_PRICE_UPDATED.equalsIgnoreCase(event.getEventType())) {
                continue;
            }
            BranchPricePayloadDto payload = parsePayload(event.getPayload(), BranchPricePayloadDto.class);
            if (payload != null && branchId.equals(payload.getBranchId()) && payload.getProductId() != null) {
                productIds.add(payload.getProductId());
            }
        }
        return productIds;
    }

    private <T> T parsePayload(JsonNode node, Class<T> targetClass) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            return objectMapper.treeToValue(node, targetClass);
        } catch (Exception ex) {
            return null;
        }
    }

    private String normalizeNullable(String value) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : null;
    }
}
