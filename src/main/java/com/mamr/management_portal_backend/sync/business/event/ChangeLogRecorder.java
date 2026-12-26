package com.mamr.management_portal_backend.sync.business.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mamr.management_portal_backend.catalog.business.event.PortalCatalogChangeEvent;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBrand;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductConversion;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductManufacturer;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductSupplier;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBarcodeRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBrandRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductCategoryRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductConversionRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductManufacturerRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductSupplierRepository;
import com.mamr.management_portal_backend.common.business.util.PricingCalculator;
import com.mamr.management_portal_backend.pricing.business.event.PortalBranchPriceChangeEvent;
import com.mamr.management_portal_backend.pricing.persistence.model.BranchProductPrice;
import com.mamr.management_portal_backend.pricing.persistence.repository.BranchProductPriceRepository;
import com.mamr.management_portal_backend.sync.persistence.model.CentralChangeLog;
import com.mamr.management_portal_backend.sync.persistence.repository.CentralChangeLogRepository;
import com.mamr.management_portal_backend.sync.presentation.dto.SyncEventTypes;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.BranchPricePayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.HierarchyPayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.ProductSoftDeletePayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.ProductUpsertPayloadDto;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ChangeLogRecorder {

    // Shared PostgreSQL transaction advisory lock key serializing central_change_log commits
    public static final long SYNC_LOG_ADVISORY_LOCK_ID = 7_420_001L;

    private final CentralChangeLogRepository centralChangeLogRepository;
    private final ProductCategoryRepository categoryRepository;
    private final ProductBrandRepository brandRepository;
    private final ProductGroupRepository productGroupRepository;
    private final ProductManufacturerRepository manufacturerRepository;
    private final ProductSupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final ProductConversionRepository productConversionRepository;
    private final BranchProductPriceRepository branchProductPriceRepository;
    private final EntityManager entityManager;
    private final ObjectMapper objectMapper;

    // Synchronous Portal admin event listeners (execute inside originating @Transactional boundary)

    @EventListener
    public void onPortalCatalogChange(PortalCatalogChangeEvent event) {
        Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        Object payloadDto = switch (event.eventType()) {
            case SyncEventTypes.HIERARCHY_UPSERTED -> buildHierarchyPayload(null, event.entityType(), event.entityId());
            case SyncEventTypes.PRODUCT_UPSERTED -> buildProductUpsertPayload(null, event.entityId());
            case SyncEventTypes.PRODUCT_SOFT_DELETED -> buildProductSoftDeletePayload(null, event.entityId());
            default -> throw new IllegalArgumentException("Unsupported catalog change event type: " + event.eventType());
        };
        appendChangeLog(event.entityType(), event.entityId(), event.operation(), null, payloadDto, occurredAt);
    }

    @EventListener
    public void onPortalBranchPriceChange(PortalBranchPriceChangeEvent event) {
        Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        BranchProductPrice price = branchProductPriceRepository.findById(event.branchProductPriceId())
                .orElseThrow(() -> new IllegalStateException("BranchProductPrice not found for change log: " + event.branchProductPriceId()));
        BranchPricePayloadDto payloadDto = buildBranchPricePayload(null, price);
        appendChangeLog("BRANCH_PRICE", price.getId(), event.operation(), event.targetBranchId(), payloadDto, occurredAt);
    }

    // Advisory-locked central_change_log writer shared by Portal events and SyncPushService

    public Long appendChangeLog(String entityType, UUID entityId, String operation, UUID targetBranchId, Object payloadDto, Instant createdAt) {
        JsonNode payloadJson = objectMapper.valueToTree(payloadDto);
        acquireExclusiveSyncLock();

        CentralChangeLog entry = CentralChangeLog.builder()
                .entityType(entityType)
                .entityId(entityId)
                .operation(operation)
                .targetBranchId(targetBranchId)
                .payload(payloadJson)
                .createdAt(createdAt != null ? createdAt : Instant.now())
                .build();

        CentralChangeLog saved = centralChangeLogRepository.saveAndFlush(entry);
        return saved.getSyncVersion();
    }

    // Batch change-log writers: prefetch all associations and serialize payloads BEFORE acquiring the advisory lock

    public void appendProductUpsertsBatch(List<Product> products, Instant createdAt) {
        if (products == null || products.isEmpty()) {
            return;
        }
        Instant effectiveCreatedAt = createdAt != null ? createdAt : Instant.now();
        List<UUID> productIds = products.stream().map(Product::getId).toList();

        Map<UUID, List<ProductBarcode>> barcodesByProduct = new HashMap<>();
        for (ProductBarcode pb : productBarcodeRepository.findActiveByProductIds(productIds)) {
            barcodesByProduct.computeIfAbsent(pb.getProduct().getId(), k -> new ArrayList<>()).add(pb);
        }

        Map<UUID, List<ProductConversion>> conversionsByChild = new HashMap<>();
        for (ProductConversion conv : productConversionRepository.findByChildProductIdInWithParent(productIds)) {
            conversionsByChild.computeIfAbsent(conv.getChildProduct().getId(), k -> new ArrayList<>()).add(conv);
        }

        List<CentralChangeLog> entries = new ArrayList<>(products.size());
        for (Product product : products) {
            ProductUpsertPayloadDto payloadDto = assembleProductUpsertPayload(
                    null,
                    product,
                    barcodesByProduct.getOrDefault(product.getId(), List.of()),
                    conversionsByChild.getOrDefault(product.getId(), List.of())
            );
            entries.add(CentralChangeLog.builder()
                    .entityType("PRODUCT")
                    .entityId(product.getId())
                    .operation("UPSERT")
                    .targetBranchId(null)
                    .payload(objectMapper.valueToTree(payloadDto))
                    .createdAt(effectiveCreatedAt)
                    .build());
        }

        acquireExclusiveSyncLock();
        centralChangeLogRepository.saveAllAndFlush(entries);
    }

    public void appendBranchPriceChangesBatch(List<BranchProductPrice> prices, String operation, Instant createdAt) {
        if (prices == null || prices.isEmpty()) {
            return;
        }
        Instant effectiveCreatedAt = createdAt != null ? createdAt : Instant.now();
        List<CentralChangeLog> entries = new ArrayList<>(prices.size());
        for (BranchProductPrice price : prices) {
            BranchPricePayloadDto payloadDto = buildBranchPricePayload(null, price);
            entries.add(CentralChangeLog.builder()
                    .entityType("BRANCH_PRICE")
                    .entityId(price.getId())
                    .operation(operation)
                    .targetBranchId(price.getBranch().getId())
                    .payload(objectMapper.valueToTree(payloadDto))
                    .createdAt(effectiveCreatedAt)
                    .build());
        }

        acquireExclusiveSyncLock();
        centralChangeLogRepository.saveAllAndFlush(entries);
    }

    public void appendHierarchyUpsertsBatch(String entityType, List<UUID> entityIds, Instant createdAt) {
        if (entityIds == null || entityIds.isEmpty()) {
            return;
        }
        Instant effectiveCreatedAt = createdAt != null ? createdAt : Instant.now();
        List<CentralChangeLog> entries = new ArrayList<>(entityIds.size());
        for (UUID entityId : entityIds) {
            HierarchyPayloadDto payloadDto = buildHierarchyPayload(null, entityType, entityId);
            entries.add(CentralChangeLog.builder()
                    .entityType(entityType)
                    .entityId(entityId)
                    .operation("UPSERT")
                    .targetBranchId(null)
                    .payload(objectMapper.valueToTree(payloadDto))
                    .createdAt(effectiveCreatedAt)
                    .build());
        }

        acquireExclusiveSyncLock();
        centralChangeLogRepository.saveAllAndFlush(entries);
    }

    private void acquireExclusiveSyncLock() {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(:lockId)")
                .setParameter("lockId", SYNC_LOG_ADVISORY_LOCK_ID)
                .getSingleResult();
    }

    // Canonical sync payload builders

    public HierarchyPayloadDto buildHierarchyPayload(UUID originBranchId, String entityType, UUID entityId) {
        return switch (entityType) {
            case "CATEGORY" -> {
                ProductCategory cat = categoryRepository.findById(entityId)
                        .orElseThrow(() -> new IllegalStateException("Category not found for change log: " + entityId));
                yield HierarchyPayloadDto.builder()
                        .originBranchId(originBranchId)
                        .id(cat.getId())
                        .name(cat.getName())
                        .code(cat.getCode())
                        .updatedAt(cat.getUpdatedAt())
                        .deletedAt(cat.getDeletedAt())
                        .build();
            }
            case "BRAND" -> {
                ProductBrand brand = brandRepository.findById(entityId)
                        .orElseThrow(() -> new IllegalStateException("Brand not found for change log: " + entityId));
                yield HierarchyPayloadDto.builder()
                        .originBranchId(originBranchId)
                        .id(brand.getId())
                        .categoryId(brand.getCategory() != null ? brand.getCategory().getId() : null)
                        .name(brand.getName())
                        .code(brand.getCode())
                        .updatedAt(brand.getUpdatedAt())
                        .deletedAt(brand.getDeletedAt())
                        .build();
            }
            case "PRODUCT_GROUP" -> {
                ProductGroup group = productGroupRepository.findById(entityId)
                        .orElseThrow(() -> new IllegalStateException("ProductGroup not found for change log: " + entityId));
                yield HierarchyPayloadDto.builder()
                        .originBranchId(originBranchId)
                        .id(group.getId())
                        .categoryId(group.getCategory() != null ? group.getCategory().getId() : null)
                        .brandId(group.getBrand() != null ? group.getBrand().getId() : null)
                        .name(group.getName())
                        .code(group.getCode())
                        .isPriceUnified(group.isPriceUnified())
                        .updatedAt(group.getUpdatedAt())
                        .deletedAt(group.getDeletedAt())
                        .build();
            }
            case "MANUFACTURER" -> {
                ProductManufacturer manufacturer = manufacturerRepository.findById(entityId)
                        .orElseThrow(() -> new IllegalStateException("Manufacturer not found for change log: " + entityId));
                yield HierarchyPayloadDto.builder()
                        .originBranchId(originBranchId)
                        .id(manufacturer.getId())
                        .name(manufacturer.getName())
                        .updatedAt(manufacturer.getUpdatedAt())
                        .deletedAt(manufacturer.getDeletedAt())
                        .build();
            }
            case "SUPPLIER" -> {
                ProductSupplier supplier = supplierRepository.findById(entityId)
                        .orElseThrow(() -> new IllegalStateException("Supplier not found for change log: " + entityId));
                yield HierarchyPayloadDto.builder()
                        .originBranchId(originBranchId)
                        .id(supplier.getId())
                        .name(supplier.getName())
                        .updatedAt(supplier.getUpdatedAt())
                        .deletedAt(supplier.getDeletedAt())
                        .build();
            }
            default -> throw new IllegalArgumentException("Unsupported hierarchy entity type: " + entityType);
        };
    }

    public ProductUpsertPayloadDto buildProductUpsertPayload(UUID originBranchId, UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalStateException("Product not found for change log: " + productId));

        List<ProductBarcode> activeBarcodes = productBarcodeRepository.findActiveByProductId(productId);
        List<ProductConversion> conversions = productConversionRepository.findByChildProductIdWithParent(productId);
        return assembleProductUpsertPayload(originBranchId, product, activeBarcodes, conversions);
    }

    private ProductUpsertPayloadDto assembleProductUpsertPayload(UUID originBranchId, Product product,
                                                                 List<ProductBarcode> activeBarcodes,
                                                                 List<ProductConversion> conversionEntities) {
        List<ProductUpsertPayloadDto.BarcodePayloadDto> barcodes = activeBarcodes.stream()
                .map(b -> ProductUpsertPayloadDto.BarcodePayloadDto.builder()
                        .id(b.getId())
                        .barcode(b.getBarcode())
                        .isPrimary(b.isPrimary())
                        .updatedAt(b.getUpdatedAt())
                        .deletedAt(b.getDeletedAt())
                        .build())
                .toList();

        List<ProductUpsertPayloadDto.ConversionPayloadDto> conversions = conversionEntities.stream()
                .map(c -> ProductUpsertPayloadDto.ConversionPayloadDto.builder()
                        .id(c.getId())
                        .parentProductId(c.getParentProduct().getId())
                        .childProductId(c.getChildProduct().getId())
                        .parentQuantity(c.getParentQuantity())
                        .childQuantity(c.getChildQuantity())
                        .isDefault(c.isDefault())
                        .build())
                .toList();

        List<ProductUpsertPayloadDto.MaterialPayloadDto> materials = product.getMaterials().stream()
                .map(m -> ProductUpsertPayloadDto.MaterialPayloadDto.builder()
                        .id(m.getId())
                        .materialProductId(m.getMaterialProduct().getId())
                        .quantity(PricingCalculator.normalizeQuantity(m.getQuantity()))
                        .build())
                .toList();

        List<UUID> supplierIds = product.getSuppliers().stream()
                .map(ProductSupplier::getId)
                .distinct()
                .toList();

        return ProductUpsertPayloadDto.builder()
                .originBranchId(originBranchId)
                .id(product.getId())
                .code(product.getCode())
                .name(product.getName())
                .type(product.getType().name())
                .status(product.getStatus().name())
                .categoryId(product.getCategory() != null ? product.getCategory().getId() : null)
                .productGroupId(product.getProductGroup() != null ? product.getProductGroup().getId() : null)
                .manufacturerId(product.getManufacturer() != null ? product.getManufacturer().getId() : null)
                .baseBuyingPrice(PricingCalculator.normalizeMoney(product.getBaseBuyingPrice()))
                .baseSellingPrice(PricingCalculator.normalizeMoney(product.getBaseSellingPrice()))
                .expectedMarkupPercentage(PricingCalculator.normalizeNullableMoney(product.getExpectedMarkupPercentage()))
                .minStockLevel(PricingCalculator.normalizeNullableQuantity(product.getMinStockLevel()))
                .maxStockLevel(PricingCalculator.normalizeNullableQuantity(product.getMaxStockLevel()))
                .imageUrl(product.getImageUrl())
                .catalogRevision(product.getCatalogRevision())
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .deletedAt(product.getDeletedAt())
                .barcodes(barcodes)
                .conversions(conversions)
                .materials(materials)
                .supplierIds(supplierIds)
                .build();
    }

    public ProductSoftDeletePayloadDto buildProductSoftDeletePayload(UUID originBranchId, UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalStateException("Product not found for soft-delete change log: " + productId));

        return ProductSoftDeletePayloadDto.builder()
                .originBranchId(originBranchId)
                .productId(product.getId())
                .catalogRevision(product.getCatalogRevision())
                .deletedAt(product.getDeletedAt())
                .updatedAt(product.getUpdatedAt())
                .build();
    }

    public BranchPricePayloadDto buildBranchPricePayload(UUID originBranchId, BranchProductPrice price) {
        return BranchPricePayloadDto.builder()
                .originBranchId(originBranchId)
                .id(price.getId())
                .branchId(price.getBranch().getId())
                .productId(price.getProduct().getId())
                .sellingPrice(PricingCalculator.normalizeMoney(price.getSellingPrice()))
                .expectedMarkupPercentage(PricingCalculator.normalizeNullableMoney(price.getExpectedMarkupPercentage()))
                .priceVersion(price.getPriceVersion())
                .updatedAt(price.getUpdatedAt())
                .deletedAt(price.getDeletedAt())
                .build();
    }
}
