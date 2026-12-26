package com.mamr.management_portal_backend.sync;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mamr.management_portal_backend.branch.business.security.BranchPrincipal;
import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.catalog.business.service.CatalogTreeService;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBarcodeRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductCategoryRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.TreeSearchFilter;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductTreeResponseDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductTreeStatisticsDto;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.pricing.business.service.PricingMatrixService;
import com.mamr.management_portal_backend.pricing.persistence.repository.BranchProductPriceRepository;
import com.mamr.management_portal_backend.pricing.presentation.dto.ApplyPricingMode;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.ApplyAllPricingRequest;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.UpdateBranchPriceRequest;
import com.mamr.management_portal_backend.sync.business.service.SyncPullService;
import com.mamr.management_portal_backend.sync.business.service.SyncPushService;
import com.mamr.management_portal_backend.sync.persistence.repository.CentralChangeLogRepository;
import com.mamr.management_portal_backend.sync.persistence.repository.SyncConflictRepository;
import com.mamr.management_portal_backend.sync.persistence.repository.SyncInboxRepository;
import com.mamr.management_portal_backend.sync.presentation.dto.SyncEventTypes;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.HierarchyPayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.payload.ProductUpsertPayloadDto;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncEventRequestDto;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncPushRequestDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncPullResponseDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncPushResponseDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

@SpringBootTest
class SyncHardeningAndOptimizationTest {

    @Autowired
    private SyncPushService syncPushService;

    @Autowired
    private SyncPullService syncPullService;

    @Autowired
    private CatalogTreeService catalogTreeService;

    @Autowired
    private PricingMatrixService pricingMatrixService;

    @Autowired
    private BranchRepository branchRepository;

    @MockitoSpyBean
    private ProductCategoryRepository categoryRepository;

    @Autowired
    private ProductGroupRepository productGroupRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductBarcodeRepository productBarcodeRepository;

    @Autowired
    private BranchProductPriceRepository branchProductPriceRepository;

    @Autowired
    private SyncInboxRepository syncInboxRepository;

    @Autowired
    private SyncConflictRepository syncConflictRepository;

    @Autowired
    private CentralChangeLogRepository centralChangeLogRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private String tag;
    private Branch branch;
    private final List<UUID> createdEventIds = new ArrayList<>();
    private final List<UUID> createdCategoryIds = new ArrayList<>();
    private final List<UUID> createdProductIds = new ArrayList<>();
    private final List<UUID> createdGroupIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        tag = "SH" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        branch = branchRepository.saveAndFlush(Branch.builder()
                .id(UuidV7Generator.next())
                .code("BR-" + tag)
                .name("Hardening Branch " + tag)
                .apiTokenHash("hash-" + tag)
                .status(BranchStatus.ACTIVE)
                .lastPulledVersion(0L)
                .build());
    }

    @AfterEach
    void tearDown() {
        reset(categoryRepository);
        // Clean up test data in FK-safe order
        for (UUID eventId : createdEventIds) {
            syncConflictRepository.findAll().stream()
                    .filter(c -> c.getEventId().equals(eventId))
                    .forEach(c -> syncConflictRepository.deleteById(c.getId()));
            if (syncInboxRepository.existsById(eventId)) {
                syncInboxRepository.deleteById(eventId);
            }
        }
        for (UUID productId : createdProductIds) {
            if (branch != null) {
                branchProductPriceRepository.findByBranchIdAndProductId(branch.getId(), productId)
                        .ifPresent(branchProductPriceRepository::delete);
            }
            productRepository.findById(productId).ifPresent(p -> {
                productBarcodeRepository.findActiveByProductId(productId).forEach(productBarcodeRepository::delete);
                productRepository.delete(p);
            });
        }
        for (UUID groupId : createdGroupIds) {
            productGroupRepository.findById(groupId).ifPresent(productGroupRepository::delete);
        }
        for (UUID catId : createdCategoryIds) {
            categoryRepository.findById(catId).ifPresent(categoryRepository::delete);
        }
        if (branch != null) {
            centralChangeLogRepository.findAll().stream()
                    .filter(cl -> branch.getId().equals(cl.getTargetBranchId())
                            || createdProductIds.contains(cl.getEntityId())
                            || createdCategoryIds.contains(cl.getEntityId())
                            || createdGroupIds.contains(cl.getEntityId()))
                    .forEach(centralChangeLogRepository::delete);
            branchRepository.findById(branch.getId()).ifPresent(branchRepository::delete);
        }
    }

    @Test
    void syncPushIsolatesConcurrentConstraintAndTransientFailuresWithoutAbortingBatch() {
        UUID collidingCatId = UuidV7Generator.next();
        UUID transientCatId = UuidV7Generator.next();
        UUID validCatId = UuidV7Generator.next();
        createdCategoryIds.addAll(List.of(collidingCatId, transientCatId, validCatId));

        UUID event1 = UuidV7Generator.next();
        UUID event2 = UuidV7Generator.next();
        UUID event3 = UuidV7Generator.next();
        createdEventIds.addAll(List.of(event1, event2, event3));

        // Simulate concurrent unique constraint violation on collidingCatId, transient error on transientCatId, real save on validCatId
        doThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint \"uq_product_categories_name_active\""))
                .when(categoryRepository).saveAndFlush(argThat(cat -> cat != null && collidingCatId.equals(cat.getId())));
        doThrow(new RuntimeException("Simulated transient DB timeout"))
                .when(categoryRepository).saveAndFlush(argThat(cat -> cat != null && transientCatId.equals(cat.getId())));

        Instant now = Instant.now();
        SyncPushRequestDto pushReq = SyncPushRequestDto.builder()
                .branchId(branch.getId())
                .sentAtUtc(now)
                .events(List.of(
                        buildCategoryEvent(event1, collidingCatId, "Cat-Collide-" + tag, now),
                        buildCategoryEvent(event2, transientCatId, "Cat-Transient-" + tag, now),
                        buildCategoryEvent(event3, validCatId, "Cat-Valid-" + tag, now)
                ))
                .build();

        BranchPrincipal principal = new BranchPrincipal(branch.getId(), branch.getCode(), "2.1.0-test");
        SyncPushResponseDto response = syncPushService.push(principal, pushReq);

        assertThat(response.getResults()).hasSize(3);
        assertThat(response.getResults().get(0).getStatus()).isEqualTo("CONFLICT_QUARANTINED");
        assertThat(response.getResults().get(0).getErrorCode()).isEqualTo("DUPLICATE_LOOKUP_KEY");

        assertThat(response.getResults().get(1).getStatus()).isEqualTo("RETRYABLE_ERROR");
        assertThat(response.getResults().get(1).getErrorCode()).isEqualTo("TRANSIENT_ERROR");

        assertThat(response.getResults().get(2).getStatus()).isEqualTo("APPLIED");
        assertThat(response.getResults().get(2).getAssignedSyncVersion()).isNotNull();

        // Verify push telemetry updated last_sync_at & app_version without advancing last_pulled_version
        Branch updatedBranch = branchRepository.findById(branch.getId()).orElseThrow();
        assertThat(updatedBranch.getLastSyncAt()).isNotNull();
        assertThat(updatedBranch.getAppVersion()).isEqualTo("2.1.0-test");
        assertThat(updatedBranch.getLastPulledVersion()).isZero();
    }

    @Test
    void syncPushPromotesFirstActiveBarcodeToPrimaryAndPullUpdatesCursorSeparately() {
        UUID productId = UuidV7Generator.next();
        UUID eventId = UuidV7Generator.next();
        createdProductIds.add(productId);
        createdEventIds.add(eventId);

        Instant now = Instant.now();
        ProductUpsertPayloadDto payload = ProductUpsertPayloadDto.builder()
                .originBranchId(branch.getId())
                .id(productId)
                .code("CODE-" + tag)
                .name("Branch Product " + tag)
                .type("INVENTORY")
                .status("ACTIVE")
                .baseBuyingPrice(new BigDecimal("10.00"))
                .baseSellingPrice(new BigDecimal("15.00"))
                .catalogRevision(1L)
                .updatedAt(now)
                .barcodes(List.of(ProductUpsertPayloadDto.BarcodePayloadDto.builder()
                        .id(UuidV7Generator.next())
                        .barcode("BC-" + tag)
                        .isPrimary(false)
                        .updatedAt(now)
                        .build()))
                .build();

        SyncEventRequestDto event = SyncEventRequestDto.builder()
                .eventId(eventId)
                .eventType(SyncEventTypes.PRODUCT_UPSERTED)
                .aggregateType("PRODUCT")
                .aggregateId(productId)
                .originBranchId(branch.getId())
                .occurredAtUtc(now)
                .payload(objectMapper.valueToTree(payload))
                .build();

        BranchPrincipal principal = new BranchPrincipal(branch.getId(), branch.getCode(), "2.1.1-test");
        SyncPushResponseDto pushResponse = syncPushService.push(principal, SyncPushRequestDto.builder()
                .branchId(branch.getId())
                .sentAtUtc(now)
                .events(List.of(event))
                .build());

        assertThat(pushResponse.getResults()).hasSize(1);
        assertThat(pushResponse.getResults().get(0).getStatus()).isEqualTo("APPLIED");
        Long assignedVersion = pushResponse.getResults().get(0).getAssignedSyncVersion();
        assertThat(assignedVersion).isNotNull();

        List<ProductBarcode> savedBarcodes = productBarcodeRepository.findActiveByProductId(productId);
        assertThat(savedBarcodes).hasSize(1);
        assertThat(savedBarcodes.get(0).isPrimary()).isTrue();

        // Pull from version before assignedVersion and confirm separate telemetry update
        SyncPullResponseDto pullResponse = syncPullService.pull(principal, Math.max(0L, assignedVersion - 1L), 50);
        assertThat(pullResponse.getChanges()).anyMatch(c -> c.getEntityId().equals(productId));

        SyncPullResponseDto followUpPull = syncPullService.pull(principal, pullResponse.getNextCursor(), 50);
        assertThat(followUpPull.getNextCursor()).isEqualTo(pullResponse.getNextCursor());

        Branch afterPull = branchRepository.findById(branch.getId()).orElseThrow();
        assertThat(afterPull.getLastPulledVersion()).isGreaterThanOrEqualTo(pullResponse.getNextCursor());
    }

    @Test
    void treeStatisticsFilteredTreeAndBatchChangeLogsWorkUnderOpenInViewFalse() {
        Instant now = Instant.now();
        ProductCategory cat = categoryRepository.saveAndFlush(ProductCategory.builder()
                .id(UuidV7Generator.next())
                .name("TreeCat-" + tag)
                .code("TC-" + tag)
                .updatedAt(now)
                .build());
        createdCategoryIds.add(cat.getId());

        ProductGroup group = productGroupRepository.saveAndFlush(ProductGroup.builder()
                .id(UuidV7Generator.next())
                .category(cat)
                .name("TreeGrp-" + tag)
                .code("TG-" + tag)
                .isPriceUnified(true)
                .updatedAt(now)
                .build());
        createdGroupIds.add(group.getId());

        Product p1 = createActiveProduct("P1-" + tag, cat, group, "BC1-" + tag);
        Product p2 = createActiveProduct("P2-" + tag, cat, group, "BC2-" + tag);
        createdProductIds.addAll(List.of(p1.getId(), p2.getId()));

        // Verify SQL-count getTreeStatistics matches full tree counts
        ProductTreeStatisticsDto stats = catalogTreeService.getTreeStatistics();
        assertThat(stats.getTotalCategories()).isGreaterThanOrEqualTo(1L);
        assertThat(stats.getTotalGroups()).isGreaterThanOrEqualTo(1L);
        assertThat(stats.getTotalProducts()).isGreaterThanOrEqualTo(2L);
        assertThat(stats.getActiveProductsCount()).isGreaterThanOrEqualTo(2L);

        // Verify filtered getFullTree returns scoped category with both products
        TreeSearchFilter filter = new TreeSearchFilter();
        filter.setCategoryId(cat.getId());
        filter.setStatus(ProductStatus.ACTIVE);
        ProductTreeResponseDto filtered = catalogTreeService.getFullTree(filter);
        assertThat(filtered.getTree()).hasSize(1);
        assertThat(filtered.getTree().get(0).getProductCount()).isEqualTo(2);

        // Verify batch change-log recording on updateGroupSellingPrice and applyAllBranches
        long beforeLogCount = centralChangeLogRepository.count();
        catalogTreeService.updateGroupSellingPrice(group.getId(), new BigDecimal("25.00"));
        assertThat(centralChangeLogRepository.count()).isEqualTo(beforeLogCount + 2);

        UpdateBranchPriceRequest overrideReq = new UpdateBranchPriceRequest();
        overrideReq.setSellingPrice(new BigDecimal("29.00"));
        pricingMatrixService.upsertBranchPrice(branch.getId(), p1.getId(), overrideReq);

        long beforeApplyAll = centralChangeLogRepository.count();
        ApplyAllPricingRequest applyAll = new ApplyAllPricingRequest();
        applyAll.setProductId(p1.getId());
        applyAll.setSellingPrice(new BigDecimal("30.00"));
        applyAll.setMode(ApplyPricingMode.OVERWRITE_ALL);
        applyAll.setPropagateGroupSellingPrice(true);
        pricingMatrixService.applyAllBranches(applyAll);

        // 2 products + 1 cleared branch override = 3 change-log entries
        assertThat(centralChangeLogRepository.count()).isEqualTo(beforeApplyAll + 3);
    }

    private SyncEventRequestDto buildCategoryEvent(UUID eventId, UUID categoryId, String name, Instant now) {
        HierarchyPayloadDto payload = HierarchyPayloadDto.builder()
                .originBranchId(branch.getId())
                .id(categoryId)
                .name(name)
                .code("CODE-" + categoryId.toString().substring(0, 8))
                .updatedAt(now)
                .build();
        return SyncEventRequestDto.builder()
                .eventId(eventId)
                .eventType(SyncEventTypes.HIERARCHY_UPSERTED)
                .aggregateType("CATEGORY")
                .aggregateId(categoryId)
                .originBranchId(branch.getId())
                .occurredAtUtc(now)
                .payload(objectMapper.valueToTree(payload))
                .build();
    }

    private Product createActiveProduct(String name, ProductCategory cat, ProductGroup group, String barcode) {
        Instant now = Instant.now();
        Product product = Product.builder()
                .id(UuidV7Generator.next())
                .code("C-" + barcode)
                .name(name)
                .type(ProductType.INVENTORY)
                .status(ProductStatus.ACTIVE)
                .category(cat)
                .productGroup(group)
                .baseBuyingPrice(new BigDecimal("10.00"))
                .baseSellingPrice(new BigDecimal("15.00"))
                .expectedMarkupPercentage(new BigDecimal("50.00"))
                .catalogRevision(1L)
                .build();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        product.getBarcodes().add(ProductBarcode.builder()
                .id(UuidV7Generator.next())
                .product(product)
                .barcode(barcode)
                .isPrimary(true)
                .updatedAt(now)
                .build());
        return productRepository.saveAndFlush(product);
    }
}
