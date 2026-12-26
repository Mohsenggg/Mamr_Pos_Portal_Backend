package com.mamr.management_portal_backend.pricing.business.service;

import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.catalog.business.mapper.CatalogMapper;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBarcodeRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.common.business.exception.ResourceNotFoundException;
import com.mamr.management_portal_backend.common.business.util.PaginationUtils;
import com.mamr.management_portal_backend.common.business.util.PricingCalculator;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import com.mamr.management_portal_backend.pricing.business.event.PortalBranchPriceChangeEvent;
import com.mamr.management_portal_backend.pricing.persistence.model.BranchProductPrice;
import com.mamr.management_portal_backend.pricing.persistence.repository.BranchProductPriceRepository;
import com.mamr.management_portal_backend.pricing.presentation.dto.ApplyPricingMode;
import com.mamr.management_portal_backend.pricing.presentation.dto.PriceSource;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.ApplyAllPricingRequest;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.PricingMatrixFilter;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.UpdateBranchPriceRequest;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.ApplyAllPricingResponse;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.BranchPriceCellDto;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.BranchPriceResponseDto;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.GroupedPricingMatrixRowDto;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.PricingMatrixRowDto;
import com.mamr.management_portal_backend.sync.business.event.ChangeLogRecorder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PricingMatrixService {

    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "productName");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "productName", "productCode", "branchCode", "branchName", "baseSellingPrice", "baseBuyingPrice", "actualSellingPrice", "updatedAt"
    );
    private static final Set<String> ALLOWED_GROUPED_SORT_FIELDS = Set.of(
            "productName", "productCode", "baseSellingPrice", "baseBuyingPrice", "updatedAt"
    );

    private final EntityManager entityManager;
    private final BranchRepository branchRepository;
    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final BranchProductPriceRepository branchProductPriceRepository;
    private final CatalogMapper catalogMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final ChangeLogRecorder changeLogRecorder;

    // Pricing Matrix read operations

    @Transactional(readOnly = true)
    public PageResponseDto<PricingMatrixRowDto> getPricingMatrix(PricingMatrixFilter filter, Pageable pageable) {
        Pageable normalized = PaginationUtils.normalize(pageable, DEFAULT_PAGE_SIZE, DEFAULT_SORT, ALLOWED_SORT_FIELDS);

        Map<String, Object> params = new HashMap<>();
        String whereClause = buildMatrixWhereClause(filter, params);
        String orderByClause = buildMatrixOrderByClause(normalized.getSort());

        String baseFrom = " FROM Branch b CROSS JOIN Product p LEFT JOIN p.productGroup pg LEFT JOIN BranchProductPrice bpp ON bpp.branch = b AND bpp.product = p AND bpp.deletedAt IS NULL ";
        String selectJpql = "SELECT b, p, pg, bpp" + baseFrom + whereClause + orderByClause;

        long total = countPricingMatrixRows(filter, baseFrom, whereClause, params);

        if (total == 0L) {
            Page<PricingMatrixRowDto> emptyPage = new PageImpl<>(Collections.emptyList(), normalized, 0L);
            return PageResponseDto.from(emptyPage, row -> row);
        }

        TypedQuery<Object[]> dataQuery = entityManager.createQuery(selectJpql, Object[].class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult((int) normalized.getOffset());
        dataQuery.setMaxResults(normalized.getPageSize());
        List<Object[]> tuples = dataQuery.getResultList();

        List<UUID> productIds = tuples.stream().map(t -> ((Product) t[1]).getId()).distinct().toList();
        Map<UUID, List<ProductBarcode>> barcodesByProduct = groupBarcodesByProduct(productBarcodeRepository.findActiveByProductIds(productIds));

        List<PricingMatrixRowDto> rows = new ArrayList<>(tuples.size());
        for (Object[] tuple : tuples) {
            Branch branch = (Branch) tuple[0];
            Product product = (Product) tuple[1];
            ProductGroup group = (ProductGroup) tuple[2];
            BranchProductPrice bpp = (BranchProductPrice) tuple[3];
            rows.add(toMatrixRowDto(branch, product, group, bpp, barcodesByProduct.getOrDefault(product.getId(), List.of())));
        }

        Page<PricingMatrixRowDto> page = new PageImpl<>(rows, normalized, total);
        return PageResponseDto.from(page, row -> row);
    }

    @Transactional(readOnly = true)
    public PageResponseDto<GroupedPricingMatrixRowDto> getGroupedPricingMatrix(PricingMatrixFilter filter, Pageable pageable) {
        Pageable normalized = PaginationUtils.normalize(pageable, DEFAULT_PAGE_SIZE, DEFAULT_SORT, ALLOWED_GROUPED_SORT_FIELDS);

        Map<String, Object> params = new HashMap<>();
        String whereClause = buildGroupedMatrixWhereClause(filter, params);
        String orderByClause = buildGroupedMatrixOrderByClause(normalized.getSort());

        String baseFrom = " FROM Product p LEFT JOIN p.productGroup pg ";
        String countJpql = "SELECT COUNT(p.id)" + baseFrom + whereClause;
        String selectJpql = "SELECT p, pg" + baseFrom + whereClause + orderByClause;

        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        params.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();

        if (total == 0L) {
            Page<GroupedPricingMatrixRowDto> emptyPage = new PageImpl<>(Collections.emptyList(), normalized, 0L);
            return PageResponseDto.from(emptyPage, row -> row);
        }

        TypedQuery<Object[]> dataQuery = entityManager.createQuery(selectJpql, Object[].class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult((int) normalized.getOffset());
        dataQuery.setMaxResults(normalized.getPageSize());
        List<Object[]> tuples = dataQuery.getResultList();

        List<UUID> productIds = tuples.stream().map(t -> ((Product) t[0]).getId()).toList();
        Map<UUID, List<ProductBarcode>> barcodesByProduct = groupBarcodesByProduct(productBarcodeRepository.findActiveByProductIds(productIds));

        List<Branch> orderedBranches = (filter != null && filter.getBranchId() != null)
                ? branchRepository.findById(filter.getBranchId()).map(List::of).orElse(List.of())
                : branchRepository.findAllByOrderByCodeAsc();

        Map<UUID, Map<UUID, BranchProductPrice>> overridesByProductAndBranch = new HashMap<>();
        if (!orderedBranches.isEmpty()) {
            List<UUID> branchIds = orderedBranches.stream().map(Branch::getId).toList();
            List<BranchProductPrice> activeOverrides = branchProductPriceRepository.findActiveByBranchIdsAndProductIds(branchIds, productIds);
            for (BranchProductPrice bpp : activeOverrides) {
                overridesByProductAndBranch
                        .computeIfAbsent(bpp.getProduct().getId(), k -> new HashMap<>())
                        .put(bpp.getBranch().getId(), bpp);
            }
        }

        List<GroupedPricingMatrixRowDto> rows = new ArrayList<>(tuples.size());
        for (Object[] tuple : tuples) {
            Product product = (Product) tuple[0];
            ProductGroup group = (ProductGroup) tuple[1];
            rows.add(toGroupedMatrixRowDto(
                    product,
                    group,
                    barcodesByProduct.getOrDefault(product.getId(), List.of()),
                    orderedBranches,
                    overridesByProductAndBranch.getOrDefault(product.getId(), Map.of())
            ));
        }

        Page<GroupedPricingMatrixRowDto> page = new PageImpl<>(rows, normalized, total);
        return PageResponseDto.from(page, row -> row);
    }

    // Custom branch override operations

    @Transactional
    public BranchPriceResponseDto upsertBranchPrice(UUID branchId, UUID productId, UpdateBranchPriceRequest request) {
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found: " + branchId));
        Product product = productRepository.findDetailedById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        BigDecimal targetSelling = PricingCalculator.normalizeMoney(request.getSellingPrice());
        Instant now = Instant.now();

        BranchProductPrice saved = upsertSingleOverride(branch, product, targetSelling, now);

        int propagatedSiblings = 0;
        boolean shouldPropagate = Boolean.TRUE.equals(request.getPropagateGroupSellingPrice());
        if (shouldPropagate && product.getProductGroup() != null && product.getProductGroup().isPriceUnified()) {
            List<Product> siblings = productRepository.findByProductGroupIdAndDeletedAtIsNull(product.getProductGroup().getId());
            for (Product sibling : siblings) {
                if (sibling.getId().equals(product.getId())) {
                    continue;
                }
                upsertSingleOverride(branch, sibling, targetSelling, now);
                propagatedSiblings++;
            }
        }

        return BranchPriceResponseDto.builder()
                .id(saved.getId())
                .branchId(branch.getId())
                .productId(product.getId())
                .baseBuyingPrice(PricingCalculator.normalizeMoney(product.getBaseBuyingPrice()))
                .baseSellingPrice(PricingCalculator.normalizeMoney(product.getBaseSellingPrice()))
                .actualSellingPrice(PricingCalculator.normalizeMoney(saved.getSellingPrice()))
                .expectedMarkupPercentage(PricingCalculator.normalizeNullableMoney(saved.getExpectedMarkupPercentage()))
                .priceSource(PriceSource.CUSTOM)
                .isCustomOverride(true)
                .priceVersion(saved.getPriceVersion())
                .updatedAt(saved.getUpdatedAt())
                .propagatedSiblingsCount(propagatedSiblings)
                .build();
    }

    @Transactional
    public void resetBranchPrice(UUID branchId, UUID productId, boolean propagateGroupSellingPrice) {
        if (!branchRepository.existsById(branchId)) {
            throw new ResourceNotFoundException("Branch not found: " + branchId);
        }
        Product product = productRepository.findDetailedById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        Instant now = Instant.now();
        softDeleteActiveOverrideIfPresent(branchId, product.getId(), now);

        if (propagateGroupSellingPrice && product.getProductGroup() != null && product.getProductGroup().isPriceUnified()) {
            List<Product> siblings = productRepository.findByProductGroupIdAndDeletedAtIsNull(product.getProductGroup().getId());
            for (Product sibling : siblings) {
                if (!sibling.getId().equals(product.getId())) {
                    softDeleteActiveOverrideIfPresent(branchId, sibling.getId(), now);
                }
            }
        }
    }

    // Global publish / overwrite all branches

    @Transactional
    public ApplyAllPricingResponse applyAllBranches(ApplyAllPricingRequest request) {
        Product product = productRepository.findDetailedById(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + request.getProductId()));

        BigDecimal targetSelling = PricingCalculator.normalizeMoney(request.getSellingPrice());
        Instant now = Instant.now();

        List<Product> targetProducts = new ArrayList<>();
        if (Boolean.TRUE.equals(request.getPropagateGroupSellingPrice()) && product.getProductGroup() != null && product.getProductGroup().isPriceUnified()) {
            targetProducts.addAll(productRepository.findByProductGroupIdAndDeletedAtIsNull(product.getProductGroup().getId()));
        } else {
            targetProducts.add(product);
        }

        List<BranchProductPrice> clearedOverrides = new ArrayList<>();
        for (Product target : targetProducts) {
            target.setBaseSellingPrice(targetSelling);
            target.setExpectedMarkupPercentage(PricingCalculator.calculateMarkupPercentage(target.getBaseBuyingPrice(), targetSelling));
            target.setCatalogRevision(target.getCatalogRevision() + 1L);
            target.setUpdatedAt(now);

            if (request.getMode() == ApplyPricingMode.OVERWRITE_ALL) {
                List<BranchProductPrice> activeOverrides = branchProductPriceRepository.findActiveByProductId(target.getId());
                for (BranchProductPrice bpp : activeOverrides) {
                    bpp.setDeletedAt(now);
                    bpp.setPriceVersion(bpp.getPriceVersion() + 1L);
                    bpp.setUpdatedAt(now);
                    clearedOverrides.add(bpp);
                }
            }
        }

        List<Product> savedTargets = productRepository.saveAllAndFlush(targetProducts);
        List<BranchProductPrice> savedClearedOverrides = clearedOverrides.isEmpty()
                ? List.of()
                : branchProductPriceRepository.saveAllAndFlush(clearedOverrides);

        // Batch-record change logs at end of transaction to minimize exclusive advisory lock duration
        changeLogRecorder.appendProductUpsertsBatch(savedTargets, now);
        changeLogRecorder.appendBranchPriceChangesBatch(savedClearedOverrides, "SOFT_DELETE", now);

        return ApplyAllPricingResponse.builder()
                .mode(request.getMode())
                .sellingPrice(targetSelling)
                .updatedProductsCount(savedTargets.size())
                .clearedOverridesCount(savedClearedOverrides.size())
                .build();
    }

    // Internal override helpers

    private BranchProductPrice upsertSingleOverride(Branch branch, Product product, BigDecimal sellingPrice, Instant now) {
        BigDecimal expectedMarkup = PricingCalculator.calculateMarkupPercentage(product.getBaseBuyingPrice(), sellingPrice);
        BranchProductPrice existing = branchProductPriceRepository.findByBranchIdAndProductId(branch.getId(), product.getId()).orElse(null);

        BranchProductPrice saved;
        if (existing == null) {
            BranchProductPrice created = BranchProductPrice.builder()
                    .id(UuidV7Generator.next())
                    .branch(branch)
                    .product(product)
                    .sellingPrice(sellingPrice)
                    .expectedMarkupPercentage(expectedMarkup)
                    .priceVersion(1L)
                    .updatedAt(now)
                    .deletedAt(null)
                    .build();
            saved = branchProductPriceRepository.saveAndFlush(created);
        } else {
            existing.setSellingPrice(sellingPrice);
            existing.setExpectedMarkupPercentage(expectedMarkup);
            existing.setPriceVersion(existing.getPriceVersion() + 1L);
            existing.setUpdatedAt(now);
            existing.setDeletedAt(null);
            saved = branchProductPriceRepository.saveAndFlush(existing);
        }

        eventPublisher.publishEvent(PortalBranchPriceChangeEvent.upserted(saved.getId(), branch.getId(), now));
        return saved;
    }

    private void softDeleteActiveOverrideIfPresent(UUID branchId, UUID productId, Instant now) {
        branchProductPriceRepository.findActiveByBranchIdAndProductId(branchId, productId).ifPresent(bpp -> {
            bpp.setDeletedAt(now);
            bpp.setPriceVersion(bpp.getPriceVersion() + 1L);
            bpp.setUpdatedAt(now);
            BranchProductPrice saved = branchProductPriceRepository.saveAndFlush(bpp);
            eventPublisher.publishEvent(PortalBranchPriceChangeEvent.softDeleted(saved.getId(), branchId, now));
        });
    }

    // Matrix query & mapping helpers

    private long countPricingMatrixRows(PricingMatrixFilter filter, String baseFrom, String whereClause, Map<String, Object> params) {
        boolean hasPriceSource = filter != null && filter.getPriceSource() != null;
        boolean hasQuery = filter != null && filter.getQuery() != null && !filter.getQuery().trim().isEmpty();

        if (!hasPriceSource && !hasQuery) {
            long branchCount = (filter != null && filter.getBranchId() != null)
                    ? (branchRepository.existsById(filter.getBranchId()) ? 1L : 0L)
                    : branchRepository.count();
            if (branchCount == 0L) {
                return 0L;
            }
            Map<String, Object> productParams = new HashMap<>();
            StringBuilder productWhere = new StringBuilder(" WHERE p.deletedAt IS NULL");
            if (filter != null) {
                if (filter.getProductId() != null) {
                    productWhere.append(" AND p.id = :productId");
                    productParams.put("productId", filter.getProductId());
                }
                if (filter.getCategoryId() != null) {
                    productWhere.append(" AND p.category.id = :categoryId");
                    productParams.put("categoryId", filter.getCategoryId());
                }
                if (filter.getProductGroupId() != null) {
                    productWhere.append(" AND p.productGroup.id = :productGroupId");
                    productParams.put("productGroupId", filter.getProductGroupId());
                }
            }
            TypedQuery<Long> productCountQuery = entityManager.createQuery("SELECT COUNT(p.id) FROM Product p" + productWhere, Long.class);
            productParams.forEach(productCountQuery::setParameter);
            return branchCount * productCountQuery.getSingleResult();
        }

        String countJpql = "SELECT COUNT(b.id)" + baseFrom + whereClause;
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        params.forEach(countQuery::setParameter);
        return countQuery.getSingleResult();
    }

    private String buildMatrixWhereClause(PricingMatrixFilter filter, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder(" WHERE p.deletedAt IS NULL");
        if (filter == null) {
            return sb.toString();
        }
        if (filter.getBranchId() != null) {
            sb.append(" AND b.id = :branchId");
            params.put("branchId", filter.getBranchId());
        }
        if (filter.getProductId() != null) {
            sb.append(" AND p.id = :productId");
            params.put("productId", filter.getProductId());
        }
        if (filter.getCategoryId() != null) {
            sb.append(" AND p.category.id = :categoryId");
            params.put("categoryId", filter.getCategoryId());
        }
        if (filter.getProductGroupId() != null) {
            sb.append(" AND p.productGroup.id = :productGroupId");
            params.put("productGroupId", filter.getProductGroupId());
        }
        if (filter.getPriceSource() == PriceSource.CUSTOM) {
            sb.append(" AND bpp.id IS NOT NULL");
        } else if (filter.getPriceSource() == PriceSource.INHERITED) {
            sb.append(" AND bpp.id IS NULL");
        }
        if (filter.getQuery() != null && !filter.getQuery().trim().isEmpty()) {
            sb.append(" AND (LOWER(p.name) LIKE :q OR LOWER(COALESCE(p.code, '')) LIKE :q OR LOWER(b.name) LIKE :q OR LOWER(b.code) LIKE :q");
            sb.append(" OR EXISTS (SELECT 1 FROM ProductBarcode pb WHERE pb.product = p AND pb.deletedAt IS NULL AND LOWER(pb.barcode) LIKE :q))");
            params.put("q", "%" + filter.getQuery().trim().toLowerCase() + "%");
        }
        return sb.toString();
    }

    private String buildMatrixOrderByClause(Sort sort) {
        List<String> orderParts = new ArrayList<>();
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String expr = switch (order.getProperty()) {
                case "productName" -> "p.name";
                case "productCode" -> "p.code";
                case "branchCode" -> "b.code";
                case "branchName" -> "b.name";
                case "baseSellingPrice" -> "p.baseSellingPrice";
                case "baseBuyingPrice" -> "p.baseBuyingPrice";
                case "actualSellingPrice" -> "COALESCE(bpp.sellingPrice, p.baseSellingPrice)";
                case "updatedAt" -> "COALESCE(bpp.updatedAt, p.updatedAt)";
                default -> "p.name";
            };
            orderParts.add(expr + " " + dir);
        }
        orderParts.add("b.code ASC");
        orderParts.add("p.id ASC");
        return " ORDER BY " + String.join(", ", orderParts);
    }

    private String buildGroupedMatrixWhereClause(PricingMatrixFilter filter, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder(" WHERE p.deletedAt IS NULL");
        if (filter == null) {
            return sb.toString();
        }
        if (filter.getProductId() != null) {
            sb.append(" AND p.id = :productId");
            params.put("productId", filter.getProductId());
        }
        if (filter.getCategoryId() != null) {
            sb.append(" AND p.category.id = :categoryId");
            params.put("categoryId", filter.getCategoryId());
        }
        if (filter.getProductGroupId() != null) {
            sb.append(" AND p.productGroup.id = :productGroupId");
            params.put("productGroupId", filter.getProductGroupId());
        }
        if (filter.getPriceSource() == PriceSource.CUSTOM || filter.getPriceSource() == PriceSource.INHERITED) {
            String existsKeyword = filter.getPriceSource() == PriceSource.CUSTOM ? "EXISTS" : "NOT EXISTS";
            sb.append(" AND ").append(existsKeyword)
                    .append(" (SELECT 1 FROM BranchProductPrice bpp WHERE bpp.product = p AND bpp.deletedAt IS NULL");
            if (filter.getBranchId() != null) {
                sb.append(" AND bpp.branch.id = :branchId");
                params.put("branchId", filter.getBranchId());
            }
            sb.append(")");
        }
        if (filter.getQuery() != null && !filter.getQuery().trim().isEmpty()) {
            sb.append(" AND (LOWER(p.name) LIKE :q OR LOWER(COALESCE(p.code, '')) LIKE :q");
            sb.append(" OR EXISTS (SELECT 1 FROM ProductBarcode pb WHERE pb.product = p AND pb.deletedAt IS NULL AND LOWER(pb.barcode) LIKE :q))");
            params.put("q", "%" + filter.getQuery().trim().toLowerCase() + "%");
        }
        return sb.toString();
    }

    private String buildGroupedMatrixOrderByClause(Sort sort) {
        List<String> orderParts = new ArrayList<>();
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String expr = switch (order.getProperty()) {
                case "productName" -> "p.name";
                case "productCode" -> "p.code";
                case "baseSellingPrice" -> "p.baseSellingPrice";
                case "baseBuyingPrice" -> "p.baseBuyingPrice";
                case "updatedAt" -> "p.updatedAt";
                default -> "p.name";
            };
            orderParts.add(expr + " " + dir);
        }
        orderParts.add("p.id ASC");
        return " ORDER BY " + String.join(", ", orderParts);
    }

    private GroupedPricingMatrixRowDto toGroupedMatrixRowDto(
            Product product,
            ProductGroup group,
            List<ProductBarcode> barcodes,
            List<Branch> orderedBranches,
            Map<UUID, BranchProductPrice> overridesByBranch
    ) {
        ProductBarcode primary = catalogMapper.findPrimaryBarcode(barcodes);
        BigDecimal baseBuying = PricingCalculator.normalizeMoney(product.getBaseBuyingPrice());
        BigDecimal baseSelling = PricingCalculator.normalizeMoney(product.getBaseSellingPrice());
        BigDecimal globalMarkup = PricingCalculator.normalizeNullableMoney(product.getExpectedMarkupPercentage());

        List<BranchPriceCellDto> branchCells = new ArrayList<>(orderedBranches.size());
        int customOverridesCount = 0;

        for (Branch branch : orderedBranches) {
            BranchProductPrice bpp = overridesByBranch.get(branch.getId());
            boolean isCustom = bpp != null && bpp.getDeletedAt() == null;
            if (isCustom) {
                customOverridesCount++;
            }
            BigDecimal actualSelling = isCustom ? PricingCalculator.normalizeMoney(bpp.getSellingPrice()) : baseSelling;
            BigDecimal branchMarkup = isCustom && bpp.getExpectedMarkupPercentage() != null
                    ? PricingCalculator.normalizeMoney(bpp.getExpectedMarkupPercentage())
                    : globalMarkup;

            branchCells.add(BranchPriceCellDto.builder()
                    .branchId(branch.getId())
                    .branchCode(branch.getCode())
                    .branchName(branch.getName())
                    .branchStatus(branch.getStatus())
                    .actualSellingPrice(actualSelling)
                    .branchMarkupPercentage(branchMarkup)
                    .priceSource(isCustom ? PriceSource.CUSTOM : PriceSource.INHERITED)
                    .isCustomOverride(isCustom)
                    .priceVersion(isCustom ? bpp.getPriceVersion() : null)
                    .updatedAt(isCustom ? bpp.getUpdatedAt() : product.getUpdatedAt())
                    .build());
        }

        return GroupedPricingMatrixRowDto.builder()
                .productId(product.getId())
                .productCode(product.getCode())
                .productName(product.getName())
                .primaryBarcode(primary != null ? primary.getBarcode() : null)
                .productGroupId(group != null ? group.getId() : null)
                .productGroupName(group != null ? group.getName() : null)
                .isPriceUnified(group != null ? group.isPriceUnified() : null)
                .baseBuyingPrice(baseBuying)
                .baseSellingPrice(baseSelling)
                .globalMarkupPercentage(globalMarkup)
                .customOverridesCount(customOverridesCount)
                .updatedAt(product.getUpdatedAt())
                .branches(branchCells)
                .build();
    }

    private PricingMatrixRowDto toMatrixRowDto(Branch branch, Product product, ProductGroup group, BranchProductPrice bpp, List<ProductBarcode> barcodes) {
        ProductBarcode primary = catalogMapper.findPrimaryBarcode(barcodes);
        boolean isCustom = bpp != null && bpp.getDeletedAt() == null;
        BigDecimal baseBuying = PricingCalculator.normalizeMoney(product.getBaseBuyingPrice());
        BigDecimal baseSelling = PricingCalculator.normalizeMoney(product.getBaseSellingPrice());
        BigDecimal globalMarkup = PricingCalculator.normalizeNullableMoney(product.getExpectedMarkupPercentage());
        BigDecimal actualSelling = isCustom ? PricingCalculator.normalizeMoney(bpp.getSellingPrice()) : baseSelling;
        BigDecimal branchMarkup = isCustom && bpp.getExpectedMarkupPercentage() != null
                ? PricingCalculator.normalizeMoney(bpp.getExpectedMarkupPercentage())
                : globalMarkup;

        return PricingMatrixRowDto.builder()
                .branchId(branch.getId())
                .branchCode(branch.getCode())
                .branchName(branch.getName())
                .productId(product.getId())
                .productCode(product.getCode())
                .productName(product.getName())
                .primaryBarcode(primary != null ? primary.getBarcode() : null)
                .productGroupId(group != null ? group.getId() : null)
                .productGroupName(group != null ? group.getName() : null)
                .isPriceUnified(group != null ? group.isPriceUnified() : null)
                .baseBuyingPrice(baseBuying)
                .baseSellingPrice(baseSelling)
                .globalMarkupPercentage(globalMarkup)
                .actualSellingPrice(actualSelling)
                .branchMarkupPercentage(branchMarkup)
                .priceSource(isCustom ? PriceSource.CUSTOM : PriceSource.INHERITED)
                .isCustomOverride(isCustom)
                .priceVersion(isCustom ? bpp.getPriceVersion() : null)
                .updatedAt(isCustom ? bpp.getUpdatedAt() : product.getUpdatedAt())
                .build();
    }

    private Map<UUID, List<ProductBarcode>> groupBarcodesByProduct(List<ProductBarcode> barcodes) {
        Map<UUID, List<ProductBarcode>> map = new HashMap<>();
        for (ProductBarcode pb : barcodes) {
            map.computeIfAbsent(pb.getProduct().getId(), k -> new ArrayList<>()).add(pb);
        }
        return map;
    }
}
