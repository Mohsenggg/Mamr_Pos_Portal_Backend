package com.mamr.management_portal_backend.catalog.business.service;

import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.catalog.business.event.PortalCatalogChangeEvent;
import com.mamr.management_portal_backend.catalog.business.mapper.CatalogMapper;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBrand;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBarcodeRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBrandRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductCategoryRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.TreeSearchFilter;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.BrandTreeNodeDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.BulkMoveProductsResponse;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.CategoryChildNodesDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.CategoryTreeNodeDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.GroupPriceSummaryDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductGroupTreeNodeDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductTreeResponseDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductTreeStatisticsDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.TreeProductItemDto;
import com.mamr.management_portal_backend.common.business.exception.BadRequestException;
import com.mamr.management_portal_backend.common.business.exception.ConflictException;
import com.mamr.management_portal_backend.common.business.exception.ResourceNotFoundException;
import com.mamr.management_portal_backend.common.business.util.PaginationUtils;
import com.mamr.management_portal_backend.common.business.util.PricingCalculator;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import com.mamr.management_portal_backend.pricing.persistence.model.BranchProductPrice;
import com.mamr.management_portal_backend.pricing.persistence.repository.BranchProductPriceRepository;
import com.mamr.management_portal_backend.sync.business.event.ChangeLogRecorder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogTreeService {

    private static final UUID VIRTUAL_UNASSIGNED_CATEGORY_ID = UUID.nameUUIDFromBytes("virtual-category-unassigned".getBytes(StandardCharsets.UTF_8));
    private static final UUID VIRTUAL_UNASSIGNED_GROUP_ID = UUID.nameUUIDFromBytes("virtual-group-unassigned".getBytes(StandardCharsets.UTF_8));
    private static final int DEFAULT_GROUP_PAGE_SIZE = 100;
    private static final Sort DEFAULT_GROUP_PRODUCT_SORT = Sort.by(Sort.Direction.ASC, "name");
    private static final Set<String> ALLOWED_GROUP_PRODUCT_SORTS = Set.of("name", "code", "createdAt", "updatedAt", "baseSellingPrice", "baseBuyingPrice", "status");

    private final ProductCategoryRepository categoryRepository;
    private final ProductBrandRepository brandRepository;
    private final ProductGroupRepository productGroupRepository;
    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final BranchRepository branchRepository;
    private final BranchProductPriceRepository branchProductPriceRepository;
    private final CatalogMapper catalogMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final ChangeLogRecorder changeLogRecorder;
    private final EntityManager entityManager;

    // Tree read operations

    public ProductTreeResponseDto getFullTree(TreeSearchFilter filter) {
        String query = filter != null ? filter.getQuery() : null;
        UUID categoryId = filter != null ? filter.getCategoryId() : null;
        UUID brandId = filter != null ? filter.getBrandId() : null;
        ProductStatus status = filter != null ? filter.getStatus() : null;
        boolean fetchProducts = filter == null || filter.getIncludeProducts() == null || filter.getIncludeProducts();

        List<ProductCategory> allCategories = categoryRepository.findAllByDeletedAtIsNullOrderByNameAsc();
        List<ProductBrand> allBrands = brandRepository.findAllActiveWithCategory();
        List<ProductGroup> allGroups = productGroupRepository.findAllActiveWithBrandAndCategory();
        boolean hasDbProductFilter = categoryId != null || brandId != null || status != null;
        List<Product> allProducts = fetchProducts
                ? (hasDbProductFilter ? findActiveProductsForTreeFiltered(categoryId, brandId, status) : productRepository.findAllActiveForTree())
                : Collections.emptyList();

        Map<UUID, List<ProductBarcode>> barcodesByProduct = Collections.emptyMap();
        if (fetchProducts && !allProducts.isEmpty()) {
            List<ProductBarcode> barcodes = hasDbProductFilter
                    ? productBarcodeRepository.findActiveByProductIds(allProducts.stream().map(Product::getId).toList())
                    : productBarcodeRepository.findAllActiveForActiveProducts();
            barcodesByProduct = groupBarcodesByProduct(barcodes);
        }

        Map<UUID, List<TreeProductItemDto>> productsByGroupId = new HashMap<>();
        Map<UUID, List<TreeProductItemDto>> directProductsByCategoryId = new HashMap<>();
        List<TreeProductItemDto> unassignedProducts = new ArrayList<>();

        if (fetchProducts) {
            for (Product product : allProducts) {
                TreeProductItemDto item = toTreeProductItem(product, barcodesByProduct.getOrDefault(product.getId(), List.of()));
                if (product.getProductGroup() != null) {
                    productsByGroupId.computeIfAbsent(product.getProductGroup().getId(), k -> new ArrayList<>()).add(item);
                } else if (product.getCategory() != null) {
                    directProductsByCategoryId.computeIfAbsent(product.getCategory().getId(), k -> new ArrayList<>()).add(item);
                } else {
                    unassignedProducts.add(item);
                }
            }
        }

        Map<UUID, ProductGroupTreeNodeDto> groupDtoMap = new HashMap<>();
        for (ProductGroup pg : allGroups) {
            UUID catId = pg.getCategory() != null ? pg.getCategory().getId()
                    : (pg.getBrand() != null && pg.getBrand().getCategory() != null ? pg.getBrand().getCategory().getId() : null);
            UUID bId = pg.getBrand() != null ? pg.getBrand().getId() : null;
            List<TreeProductItemDto> prods = productsByGroupId.getOrDefault(pg.getId(), new ArrayList<>());

            groupDtoMap.put(pg.getId(), ProductGroupTreeNodeDto.builder()
                    .id(pg.getId())
                    .code(pg.getCode())
                    .name(pg.getName())
                    .categoryId(catId)
                    .brandId(bId)
                    .isVirtual(false)
                    .productCount(prods.size())
                    .isPriceUnified(pg.isPriceUnified())
                    .products(prods)
                    .build());
        }

        Map<UUID, BrandTreeNodeDto> brandDtoMap = new HashMap<>();
        for (ProductBrand b : allBrands) {
            UUID catId = b.getCategory() != null ? b.getCategory().getId() : null;
            brandDtoMap.put(b.getId(), BrandTreeNodeDto.builder()
                    .id(b.getId())
                    .code(b.getCode())
                    .name(b.getName())
                    .categoryId(catId)
                    .groups(new ArrayList<>())
                    .build());
        }

        for (ProductGroup pg : allGroups) {
            if (pg.getBrand() != null && brandDtoMap.containsKey(pg.getBrand().getId())) {
                ProductGroupTreeNodeDto gDto = groupDtoMap.get(pg.getId());
                if (gDto != null) {
                    brandDtoMap.get(pg.getBrand().getId()).getGroups().add(gDto);
                }
            }
        }

        for (BrandTreeNodeDto bDto : brandDtoMap.values()) {
            bDto.setGroupCount(bDto.getGroups().size());
            bDto.setProductCount(bDto.getGroups().stream().mapToInt(ProductGroupTreeNodeDto::getProductCount).sum());
        }

        List<CategoryTreeNodeDto> categoryList = new ArrayList<>();
        Map<UUID, CategoryTreeNodeDto> categoryDtoMap = new HashMap<>();
        for (ProductCategory cat : allCategories) {
            CategoryTreeNodeDto catDto = CategoryTreeNodeDto.builder()
                    .id(cat.getId())
                    .code(cat.getCode())
                    .name(cat.getName())
                    .isVirtual(false)
                    .brands(new ArrayList<>())
                    .directGroups(new ArrayList<>())
                    .build();
            categoryList.add(catDto);
            categoryDtoMap.put(cat.getId(), catDto);
        }

        for (ProductBrand b : allBrands) {
            if (b.getCategory() != null && categoryDtoMap.containsKey(b.getCategory().getId())) {
                BrandTreeNodeDto bDto = brandDtoMap.get(b.getId());
                if (bDto != null) {
                    categoryDtoMap.get(b.getCategory().getId()).getBrands().add(bDto);
                }
            }
        }

        for (ProductGroup pg : allGroups) {
            if (pg.getBrand() == null && pg.getCategory() != null && categoryDtoMap.containsKey(pg.getCategory().getId())) {
                ProductGroupTreeNodeDto gDto = groupDtoMap.get(pg.getId());
                if (gDto != null) {
                    categoryDtoMap.get(pg.getCategory().getId()).getDirectGroups().add(gDto);
                }
            }
        }

        for (Map.Entry<UUID, List<TreeProductItemDto>> entry : directProductsByCategoryId.entrySet()) {
            UUID catId = entry.getKey();
            List<TreeProductItemDto> prods = entry.getValue();
            if (!prods.isEmpty() && categoryDtoMap.containsKey(catId)) {
                CategoryTreeNodeDto catDto = categoryDtoMap.get(catId);
                UUID virtualGroupId = UUID.nameUUIDFromBytes(("virtual-direct-group-" + catId).getBytes(StandardCharsets.UTF_8));
                String codePrefix = catDto.getCode() != null ? catDto.getCode() : "CAT";
                catDto.getDirectGroups().add(ProductGroupTreeNodeDto.builder()
                        .id(virtualGroupId)
                        .code(codePrefix + "-DIRECT")
                        .name("منتجات عامة / بدون مجموعة")
                        .categoryId(catId)
                        .brandId(null)
                        .isVirtual(true)
                        .productCount(prods.size())
                        .isPriceUnified(false)
                        .products(prods)
                        .build());
            }
        }

        if (!unassignedProducts.isEmpty()) {
            ProductGroupTreeNodeDto unassignedGroup = ProductGroupTreeNodeDto.builder()
                    .id(VIRTUAL_UNASSIGNED_GROUP_ID)
                    .code("OTHER-DIRECT")
                    .name("منتجات غير مصنفة")
                    .categoryId(VIRTUAL_UNASSIGNED_CATEGORY_ID)
                    .brandId(null)
                    .isVirtual(true)
                    .productCount(unassignedProducts.size())
                    .isPriceUnified(false)
                    .products(unassignedProducts)
                    .build();

            CategoryTreeNodeDto unassignedCategory = CategoryTreeNodeDto.builder()
                    .id(VIRTUAL_UNASSIGNED_CATEGORY_ID)
                    .code("00")
                    .name("غير مصنف / أخرى")
                    .isVirtual(true)
                    .brands(new ArrayList<>())
                    .directGroups(new ArrayList<>(List.of(unassignedGroup)))
                    .build();

            categoryList.add(unassignedCategory);
        }

        for (CategoryTreeNodeDto catDto : categoryList) {
            catDto.setBrandCount(catDto.getBrands().size());
            int groupCount = catDto.getBrands().stream().mapToInt(BrandTreeNodeDto::getGroupCount).sum() + catDto.getDirectGroups().size();
            catDto.setGroupCount(groupCount);
            int pCount = catDto.getBrands().stream().mapToInt(BrandTreeNodeDto::getProductCount).sum()
                    + catDto.getDirectGroups().stream().mapToInt(ProductGroupTreeNodeDto::getProductCount).sum();
            catDto.setProductCount(pCount);
        }

        List<CategoryTreeNodeDto> filteredList = applyFilters(categoryList, query, categoryId, brandId, status);
        ProductTreeStatisticsDto stats = computeStatistics(filteredList);

        return ProductTreeResponseDto.builder()
                .tree(filteredList)
                .statistics(stats)
                .build();
    }

    public ProductTreeStatisticsDto getTreeStatistics() {
        return ProductTreeStatisticsDto.builder()
                .totalCategories(categoryRepository.countByDeletedAtIsNull())
                .totalBrands(brandRepository.countByDeletedAtIsNull())
                .totalGroups(productGroupRepository.countByDeletedAtIsNull())
                .totalProducts(productRepository.countByDeletedAtIsNull())
                .activeProductsCount(productRepository.countByStatusAndDeletedAtIsNull(ProductStatus.ACTIVE))
                .build();
    }

    private List<Product> findActiveProductsForTreeFiltered(UUID categoryId, UUID brandId, ProductStatus status) {
        StringBuilder jpql = new StringBuilder(
                "SELECT p FROM Product p LEFT JOIN FETCH p.category LEFT JOIN FETCH p.manufacturer LEFT JOIN FETCH p.productGroup pg LEFT JOIN pg.brand b WHERE p.deletedAt IS NULL"
        );
        Map<String, Object> params = new HashMap<>();
        if (categoryId != null) {
            if (VIRTUAL_UNASSIGNED_CATEGORY_ID.equals(categoryId)) {
                jpql.append(" AND p.category IS NULL AND p.productGroup IS NULL");
            } else {
                jpql.append(" AND (p.category.id = :categoryId OR pg.category.id = :categoryId OR b.category.id = :categoryId)");
                params.put("categoryId", categoryId);
            }
        }
        if (brandId != null) {
            jpql.append(" AND b.id = :brandId");
            params.put("brandId", brandId);
        }
        if (status != null) {
            jpql.append(" AND p.status = :status");
            params.put("status", status);
        }
        jpql.append(" ORDER BY p.name ASC");

        TypedQuery<Product> query = entityManager.createQuery(jpql.toString(), Product.class);
        params.forEach(query::setParameter);
        return query.getResultList();
    }

    public List<CategoryTreeNodeDto> getCategorySummaries() {
        TreeSearchFilter filter = new TreeSearchFilter();
        filter.setIncludeProducts(false);
        return getFullTree(filter).getTree();
    }

    public CategoryChildNodesDto getCategoryChildNodes(UUID categoryId) {
        List<ProductBrand> brands = brandRepository.findByCategoryIdAndDeletedAtIsNullOrderByNameAsc(categoryId);
        List<ProductGroup> directGroups = productGroupRepository.findByCategoryIdAndBrandIsNullAndDeletedAtIsNullOrderByNameAsc(categoryId);

        List<BrandTreeNodeDto> brandDtos = brands.stream().map(b -> {
            List<ProductGroup> groups = productGroupRepository.findByBrandIdAndDeletedAtIsNullOrderByNameAsc(b.getId());
            List<ProductGroupTreeNodeDto> groupDtos = groups.stream().map(g -> ProductGroupTreeNodeDto.builder()
                    .id(g.getId())
                    .code(g.getCode())
                    .name(g.getName())
                    .categoryId(categoryId)
                    .brandId(b.getId())
                    .isVirtual(false)
                    .productCount(0)
                    .isPriceUnified(g.isPriceUnified())
                    .build()).toList();

            return BrandTreeNodeDto.builder()
                    .id(b.getId())
                    .code(b.getCode())
                    .name(b.getName())
                    .categoryId(categoryId)
                    .groupCount(groupDtos.size())
                    .groups(groupDtos)
                    .build();
        }).toList();

        List<ProductGroupTreeNodeDto> directGroupDtos = directGroups.stream().map(g -> ProductGroupTreeNodeDto.builder()
                .id(g.getId())
                .code(g.getCode())
                .name(g.getName())
                .categoryId(categoryId)
                .brandId(null)
                .isVirtual(false)
                .productCount(0)
                .isPriceUnified(g.isPriceUnified())
                .build()).toList();

        return CategoryChildNodesDto.builder()
                .categoryId(categoryId)
                .brands(brandDtos)
                .directGroups(directGroupDtos)
                .build();
    }

    public List<ProductGroupTreeNodeDto> getBrandGroups(UUID brandId) {
        List<ProductGroup> groups = productGroupRepository.findByBrandIdAndDeletedAtIsNullOrderByNameAsc(brandId);
        return groups.stream().map(g -> ProductGroupTreeNodeDto.builder()
                .id(g.getId())
                .code(g.getCode())
                .name(g.getName())
                .categoryId(g.getCategory() != null ? g.getCategory().getId()
                        : (g.getBrand() != null && g.getBrand().getCategory() != null ? g.getBrand().getCategory().getId() : null))
                .brandId(brandId)
                .isVirtual(false)
                .productCount(0)
                .isPriceUnified(g.isPriceUnified())
                .build()).toList();
    }

    public PageResponseDto<TreeProductItemDto> getGroupProducts(UUID groupId, Pageable pageable) {
        Pageable normalized = PaginationUtils.normalize(pageable, DEFAULT_GROUP_PAGE_SIZE, DEFAULT_GROUP_PRODUCT_SORT, ALLOWED_GROUP_PRODUCT_SORTS);
        Page<Product> page = productRepository.findByProductGroupIdAndDeletedAtIsNull(groupId, normalized);
        List<UUID> productIds = page.getContent().stream().map(Product::getId).toList();
        if (productIds.isEmpty()) {
            return PageResponseDto.from(page, p -> toTreeProductItem(p, List.of()));
        }
        Map<UUID, List<ProductBarcode>> barcodes = groupBarcodesByProduct(productBarcodeRepository.findActiveByProductIds(productIds));
        return PageResponseDto.from(page, p -> toTreeProductItem(p, barcodes.getOrDefault(p.getId(), List.of())));
    }

    // Node creation

    @Transactional
    public CategoryTreeNodeDto createCategory(String name, String code) {
        String trimmedName = validateNodeName(name, "Category");
        if (categoryRepository.findByNameIgnoreCaseAndDeletedAtIsNull(trimmedName).isPresent()) {
            throw new ConflictException("Category with name '" + trimmedName + "' already exists");
        }

        String assignedCode = (code != null && !code.trim().isEmpty())
                ? code.trim()
                : "CAT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (categoryRepository.existsByCodeIgnoreCaseAndDeletedAtIsNull(assignedCode)) {
            throw new ConflictException("Category code already exists: " + assignedCode);
        }

        Instant now = Instant.now();
        ProductCategory saved = categoryRepository.saveAndFlush(ProductCategory.builder()
                .id(UuidV7Generator.next())
                .name(trimmedName)
                .code(assignedCode)
                .updatedAt(now)
                .build());
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("CATEGORY", saved.getId(), now));

        return CategoryTreeNodeDto.builder()
                .id(saved.getId())
                .name(saved.getName())
                .code(saved.getCode())
                .isVirtual(false)
                .brandCount(0)
                .groupCount(0)
                .productCount(0)
                .brands(new ArrayList<>())
                .directGroups(new ArrayList<>())
                .build();
    }

    @Transactional
    public BrandTreeNodeDto createBrand(String name, String code, UUID categoryId) {
        if (categoryId == null) {
            throw new BadRequestException("categoryId is required to create a brand");
        }
        ProductCategory category = categoryRepository.findByIdAndDeletedAtIsNull(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + categoryId));

        String trimmedName = validateNodeName(name, "Brand");
        if (brandRepository.existsByNameIgnoreCaseAndCategoryIdAndDeletedAtIsNull(trimmedName, categoryId)) {
            throw new ConflictException("Brand with name '" + trimmedName + "' already exists in this category");
        }

        String assignedCode = (code != null && !code.trim().isEmpty())
                ? code.trim()
                : "BR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (brandRepository.existsByCodeIgnoreCaseAndDeletedAtIsNull(assignedCode)) {
            throw new ConflictException("Brand code already exists: " + assignedCode);
        }

        Instant now = Instant.now();
        ProductBrand saved = brandRepository.saveAndFlush(ProductBrand.builder()
                .id(UuidV7Generator.next())
                .name(trimmedName)
                .code(assignedCode)
                .category(category)
                .updatedAt(now)
                .build());
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("BRAND", saved.getId(), now));

        return BrandTreeNodeDto.builder()
                .id(saved.getId())
                .name(saved.getName())
                .code(saved.getCode())
                .categoryId(category.getId())
                .groupCount(0)
                .productCount(0)
                .groups(new ArrayList<>())
                .build();
    }

    @Transactional
    public ProductGroupTreeNodeDto createProductGroup(String name, String code, UUID categoryId, UUID brandId, Boolean isPriceUnified) {
        String trimmedName = validateNodeName(name, "Product group");
        String assignedCode = (code != null && !code.trim().isEmpty())
                ? code.trim()
                : "PG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (productGroupRepository.existsByCodeIgnoreCaseAndDeletedAtIsNull(assignedCode)) {
            throw new ConflictException("Product group code already exists: " + assignedCode);
        }

        boolean unified = Boolean.TRUE.equals(isPriceUnified);
        Instant now = Instant.now();

        if (brandId != null) {
            ProductBrand brand = brandRepository.findByIdAndDeletedAtIsNull(brandId)
                    .orElseThrow(() -> new ResourceNotFoundException("Brand not found with id: " + brandId));

            ProductCategory category = brand.getCategory();
            if (category == null && categoryId != null) {
                category = categoryRepository.findByIdAndDeletedAtIsNull(categoryId).orElse(null);
            }
            if (productGroupRepository.existsByNameIgnoreCaseAndBrandIdAndDeletedAtIsNull(trimmedName, brandId)) {
                throw new ConflictException("Product group with name '" + trimmedName + "' already exists in this brand");
            }

            ProductGroup saved = productGroupRepository.saveAndFlush(ProductGroup.builder()
                    .id(UuidV7Generator.next())
                    .name(trimmedName)
                    .code(assignedCode)
                    .brand(brand)
                    .category(category)
                    .isPriceUnified(unified)
                    .updatedAt(now)
                    .build());
            eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("PRODUCT_GROUP", saved.getId(), now));

            return ProductGroupTreeNodeDto.builder()
                    .id(saved.getId())
                    .name(saved.getName())
                    .code(saved.getCode())
                    .brandId(brand.getId())
                    .categoryId(category != null ? category.getId() : null)
                    .isVirtual(false)
                    .isPriceUnified(saved.isPriceUnified())
                    .productCount(0)
                    .products(new ArrayList<>())
                    .build();
        }

        if (categoryId == null) {
            throw new BadRequestException("categoryId is required when brand is not specified");
        }
        ProductCategory category = categoryRepository.findByIdAndDeletedAtIsNull(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + categoryId));
        if (productGroupRepository.existsByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNull(trimmedName, categoryId)) {
            throw new ConflictException("Product group with name '" + trimmedName + "' already exists in this category");
        }

        ProductGroup saved = productGroupRepository.saveAndFlush(ProductGroup.builder()
                .id(UuidV7Generator.next())
                .name(trimmedName)
                .code(assignedCode)
                .brand(null)
                .category(category)
                .isPriceUnified(unified)
                .updatedAt(now)
                .build());
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("PRODUCT_GROUP", saved.getId(), now));

        return ProductGroupTreeNodeDto.builder()
                .id(saved.getId())
                .name(saved.getName())
                .code(saved.getCode())
                .brandId(null)
                .categoryId(category.getId())
                .isVirtual(false)
                .isPriceUnified(saved.isPriceUnified())
                .productCount(0)
                .products(new ArrayList<>())
                .build();
    }

    // Node soft-deletion (empty only)

    @Transactional
    public void deleteCategory(UUID id) {
        ProductCategory category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + id));

        if (brandRepository.existsByCategoryIdAndDeletedAtIsNull(id)
                || productGroupRepository.existsByCategoryIdAndDeletedAtIsNull(id)
                || productRepository.existsByCategoryIdAndDeletedAtIsNull(id)) {
            throw new ConflictException("Cannot delete Category containing brands, product groups, or products");
        }

        Instant now = Instant.now();
        category.setDeletedAt(now);
        category.setUpdatedAt(now);
        categoryRepository.saveAndFlush(category);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("CATEGORY", category.getId(), now));
    }

    @Transactional
    public void deleteBrand(UUID id) {
        ProductBrand brand = brandRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Brand not found with id: " + id));

        if (productGroupRepository.existsByBrandIdAndDeletedAtIsNull(id)) {
            throw new ConflictException("Cannot delete Brand containing product groups");
        }

        Instant now = Instant.now();
        brand.setDeletedAt(now);
        brand.setUpdatedAt(now);
        brandRepository.saveAndFlush(brand);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("BRAND", brand.getId(), now));
    }

    @Transactional
    public void deleteProductGroup(UUID id) {
        ProductGroup group = productGroupRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product Group not found with id: " + id));

        if (productRepository.existsByProductGroupIdAndDeletedAtIsNull(id)) {
            throw new ConflictException("Cannot delete Product Group containing products");
        }

        Instant now = Instant.now();
        group.setDeletedAt(now);
        group.setUpdatedAt(now);
        productGroupRepository.saveAndFlush(group);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("PRODUCT_GROUP", group.getId(), now));
    }

    // Node renaming (scoped uniqueness on active rows)

    @Transactional
    public void renameCategory(UUID id, String newName) {
        ProductCategory category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + id));

        String trimmedName = validateNodeName(newName, "Category");
        if (categoryRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(trimmedName, id)) {
            throw new ConflictException("Category with name '" + trimmedName + "' already exists");
        }

        Instant now = Instant.now();
        category.setName(trimmedName);
        category.setUpdatedAt(now);
        categoryRepository.saveAndFlush(category);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("CATEGORY", category.getId(), now));
    }

    @Transactional
    public void renameBrand(UUID id, String newName) {
        ProductBrand brand = brandRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Brand not found with id: " + id));

        String trimmedName = validateNodeName(newName, "Brand");
        UUID categoryId = brand.getCategory() != null ? brand.getCategory().getId() : null;
        if (categoryId != null && brandRepository.existsByNameIgnoreCaseAndCategoryIdAndDeletedAtIsNullAndIdNot(trimmedName, categoryId, id)) {
            throw new ConflictException("Brand with name '" + trimmedName + "' already exists in this category");
        }

        Instant now = Instant.now();
        brand.setName(trimmedName);
        brand.setUpdatedAt(now);
        brandRepository.saveAndFlush(brand);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("BRAND", brand.getId(), now));
    }

    @Transactional
    public void renameProductGroup(UUID id, String newName) {
        ProductGroup group = productGroupRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product Group not found with id: " + id));

        String trimmedName = validateNodeName(newName, "Product group");
        boolean duplicate = false;
        if (group.getBrand() != null) {
            duplicate = productGroupRepository.existsByNameIgnoreCaseAndBrandIdAndDeletedAtIsNullAndIdNot(trimmedName, group.getBrand().getId(), id);
        } else if (group.getCategory() != null) {
            duplicate = productGroupRepository.existsByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNullAndIdNot(trimmedName, group.getCategory().getId(), id);
        }
        if (duplicate) {
            throw new ConflictException("Product group with name '" + trimmedName + "' already exists in this brand/category");
        }

        Instant now = Instant.now();
        group.setName(trimmedName);
        group.setUpdatedAt(now);
        productGroupRepository.saveAndFlush(group);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("PRODUCT_GROUP", group.getId(), now));
    }

    // Node & product moving (emits events for all affected groups and products without altering prices)

    @Transactional
    public void moveBrand(UUID brandId, UUID targetCategoryId) {
        ProductBrand brand = brandRepository.findByIdAndDeletedAtIsNull(brandId)
                .orElseThrow(() -> new ResourceNotFoundException("Brand not found with id: " + brandId));
        ProductCategory targetCategory = categoryRepository.findByIdAndDeletedAtIsNull(targetCategoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Target category not found with id: " + targetCategoryId));

        if (brand.getCategory() != null && brand.getCategory().getId().equals(targetCategoryId)) {
            throw new BadRequestException("Brand is already assigned to target category");
        }
        if (brandRepository.existsByNameIgnoreCaseAndCategoryIdAndDeletedAtIsNullAndIdNot(brand.getName(), targetCategoryId, brandId)) {
            throw new ConflictException("A brand named '" + brand.getName() + "' already exists in target category");
        }

        Instant now = Instant.now();
        brand.setCategory(targetCategory);
        brand.setUpdatedAt(now);
        brandRepository.saveAndFlush(brand);

        List<ProductGroup> groups = productGroupRepository.findActiveByBrandId(brandId);
        List<UUID> groupIds = new ArrayList<>(groups.size());
        List<Product> products = Collections.emptyList();
        if (!groups.isEmpty()) {
            for (ProductGroup g : groups) {
                g.setCategory(targetCategory);
                g.setUpdatedAt(now);
                groupIds.add(g.getId());
            }
            productGroupRepository.saveAllAndFlush(groups);

            products = productRepository.findByProductGroupIdInAndDeletedAtIsNull(groupIds);
            for (Product product : products) {
                product.setCategory(targetCategory);
                product.setCatalogRevision(product.getCatalogRevision() + 1L);
                product.setUpdatedAt(now);
            }
            productRepository.saveAllAndFlush(products);
        }

        // Record change logs after all DB updates complete so the exclusive advisory lock is held minimally
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("BRAND", brand.getId(), now));
        changeLogRecorder.appendHierarchyUpsertsBatch("PRODUCT_GROUP", groupIds, now);
        changeLogRecorder.appendProductUpsertsBatch(products, now);
    }

    @Transactional
    public void moveProductGroup(UUID groupId, UUID targetBrandId) {
        ProductGroup group = productGroupRepository.findByIdAndDeletedAtIsNull(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Product Group not found with id: " + groupId));
        ProductBrand targetBrand = brandRepository.findByIdAndDeletedAtIsNull(targetBrandId)
                .orElseThrow(() -> new ResourceNotFoundException("Target brand not found with id: " + targetBrandId));

        if (group.getBrand() != null && group.getBrand().getId().equals(targetBrandId)) {
            throw new BadRequestException("Product group is already assigned to target brand");
        }
        if (productGroupRepository.existsByNameIgnoreCaseAndBrandIdAndDeletedAtIsNullAndIdNot(group.getName(), targetBrandId, groupId)) {
            throw new ConflictException("A product group named '" + group.getName() + "' already exists in target brand");
        }

        ProductCategory targetCategory = targetBrand.getCategory();
        Instant now = Instant.now();
        group.setBrand(targetBrand);
        group.setCategory(targetCategory);
        group.setUpdatedAt(now);
        productGroupRepository.saveAndFlush(group);

        List<Product> products = Collections.emptyList();
        if (targetCategory != null) {
            products = productRepository.findByProductGroupIdAndDeletedAtIsNull(groupId);
            for (Product product : products) {
                product.setCategory(targetCategory);
                product.setCatalogRevision(product.getCatalogRevision() + 1L);
                product.setUpdatedAt(now);
            }
            productRepository.saveAllAndFlush(products);
        }

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("PRODUCT_GROUP", group.getId(), now));
        changeLogRecorder.appendProductUpsertsBatch(products, now);
    }

    @Transactional
    public void moveProduct(UUID productId, UUID targetGroupId) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
        ProductGroup targetGroup = productGroupRepository.findByIdAndDeletedAtIsNull(targetGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("Target product group not found with id: " + targetGroupId));

        ProductCategory targetCategory = resolveGroupCategory(targetGroup);
        Instant now = Instant.now();
        product.setProductGroup(targetGroup);
        product.setCategory(targetCategory);
        product.setCatalogRevision(product.getCatalogRevision() + 1L);
        product.setUpdatedAt(now);
        productRepository.saveAndFlush(product);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.productUpserted(product.getId(), now));
    }

    @Transactional
    public BulkMoveProductsResponse bulkMoveProducts(List<UUID> productIds, UUID targetGroupId) {
        if (productIds == null || productIds.isEmpty()) {
            return BulkMoveProductsResponse.builder().movedCount(0).targetGroupId(targetGroupId).message("No products provided for moving").build();
        }

        ProductGroup targetGroup = productGroupRepository.findByIdAndDeletedAtIsNull(targetGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("Target product group not found with id: " + targetGroupId));
        ProductCategory targetCategory = resolveGroupCategory(targetGroup);

        List<Product> products = productRepository.findAllByIdInAndDeletedAtIsNull(productIds);
        long distinctCount = productIds.stream().distinct().count();
        if (products.size() != distinctCount) {
            List<UUID> foundIds = products.stream().map(Product::getId).toList();
            List<UUID> missingIds = productIds.stream().filter(id -> !foundIds.contains(id)).distinct().toList();
            throw new ResourceNotFoundException("Products not found or inactive: " + missingIds);
        }

        Instant now = Instant.now();
        for (Product product : products) {
            product.setProductGroup(targetGroup);
            product.setCategory(targetCategory);
            product.setCatalogRevision(product.getCatalogRevision() + 1L);
            product.setUpdatedAt(now);
        }
        productRepository.saveAllAndFlush(products);
        changeLogRecorder.appendProductUpsertsBatch(products, now);

        return BulkMoveProductsResponse.builder()
                .movedCount(products.size())
                .targetGroupId(targetGroupId)
                .message(products.size() + " products moved successfully")
                .build();
    }

    // Unified group pricing operations (flag-only toggle, discrepancy summary, global bulk update)

    @Transactional
    public void setProductGroupPriceUnification(UUID groupId, boolean isPriceUnified) {
        ProductGroup group = productGroupRepository.findByIdAndDeletedAtIsNull(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Product group not found with id: " + groupId));

        Instant now = Instant.now();
        group.setPriceUnified(isPriceUnified);
        group.setUpdatedAt(now);
        productGroupRepository.saveAndFlush(group);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("PRODUCT_GROUP", group.getId(), now));
    }

    public GroupPriceSummaryDto getGroupPriceSummary(UUID groupId, UUID branchId) {
        ProductGroup group = productGroupRepository.findByIdAndDeletedAtIsNull(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Product group not found with id: " + groupId));

        if (branchId != null && !branchRepository.existsById(branchId)) {
            throw new ResourceNotFoundException("Branch not found: " + branchId);
        }

        List<Product> products = productRepository.findByProductGroupIdAndDeletedAtIsNull(groupId);
        if (products.isEmpty()) {
            return GroupPriceSummaryDto.builder()
                    .groupId(group.getId())
                    .groupName(group.getName())
                    .isPriceUnified(group.isPriceUnified())
                    .productCount(0)
                    .distinctSellingPrices(List.of())
                    .hasPriceDiscrepancy(false)
                    .distinctBuyingPrices(List.of())
                    .hasBuyingPriceDiscrepancy(false)
                    .build();
        }

        Map<UUID, BranchProductPrice> activeBranchPrices = Collections.emptyMap();
        if (branchId != null) {
            List<UUID> productIds = products.stream().map(Product::getId).toList();
            activeBranchPrices = mapPricesByProduct(branchProductPriceRepository.findActiveByBranchIdAndProductIds(branchId, productIds));
        }

        Map<UUID, BranchProductPrice> finalBranchPrices = activeBranchPrices;
        List<BigDecimal> distinctSelling = products.stream()
                .map(p -> {
                    BranchProductPrice bpp = finalBranchPrices.get(p.getId());
                    BigDecimal raw = bpp != null ? bpp.getSellingPrice() : p.getBaseSellingPrice();
                    return PricingCalculator.normalizeMoney(raw);
                })
                .distinct()
                .sorted()
                .toList();

        List<BigDecimal> distinctBuying = products.stream()
                .map(p -> PricingCalculator.normalizeMoney(p.getBaseBuyingPrice()))
                .distinct()
                .sorted()
                .toList();

        return GroupPriceSummaryDto.builder()
                .groupId(group.getId())
                .groupName(group.getName())
                .isPriceUnified(group.isPriceUnified())
                .productCount(products.size())
                .distinctSellingPrices(distinctSelling)
                .hasPriceDiscrepancy(distinctSelling.size() > 1)
                .distinctBuyingPrices(distinctBuying)
                .hasBuyingPriceDiscrepancy(distinctBuying.size() > 1)
                .build();
    }

    @Transactional
    public void updateGroupSellingPrice(UUID groupId, BigDecimal newSellingPrice) {
        if (newSellingPrice == null || newSellingPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Selling price must be zero or positive");
        }
        productGroupRepository.findByIdAndDeletedAtIsNull(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Product group not found with id: " + groupId));

        BigDecimal normalizedSelling = PricingCalculator.normalizeMoney(newSellingPrice);
        List<Product> products = productRepository.findByProductGroupIdAndDeletedAtIsNull(groupId);
        Instant now = Instant.now();

        for (Product product : products) {
            product.setBaseSellingPrice(normalizedSelling);
            product.setExpectedMarkupPercentage(PricingCalculator.calculateMarkupPercentage(product.getBaseBuyingPrice(), normalizedSelling));
            product.setCatalogRevision(product.getCatalogRevision() + 1L);
            product.setUpdatedAt(now);
        }
        productRepository.saveAllAndFlush(products);
        changeLogRecorder.appendProductUpsertsBatch(products, now);
    }

    // Tree mapping, filtering, and statistics helpers

    private TreeProductItemDto toTreeProductItem(Product p, List<ProductBarcode> activeBarcodes) {
        ProductBarcode primary = catalogMapper.findPrimaryBarcode(activeBarcodes);
        String sku = primary != null ? primary.getBarcode() : (p.getCode() != null ? p.getCode() : "");

        return TreeProductItemDto.builder()
                .id(p.getId())
                .sku(sku)
                .name(p.getName())
                .productGroupId(p.getProductGroup() != null ? p.getProductGroup().getId() : null)
                .baseBuyingPrice(PricingCalculator.normalizeMoney(p.getBaseBuyingPrice()))
                .baseSellingPrice(PricingCalculator.normalizeMoney(p.getBaseSellingPrice()))
                .expectedMarkupPercentage(PricingCalculator.normalizeNullableMoney(p.getExpectedMarkupPercentage()))
                .vendorCode(p.getManufacturer() != null ? p.getManufacturer().getName() : null)
                .minStockLevel(PricingCalculator.normalizeNullableQuantity(p.getMinStockLevel()))
                .maxStockLevel(PricingCalculator.normalizeNullableQuantity(p.getMaxStockLevel()))
                .type(p.getType() != null ? p.getType().getValue() : "inventory")
                .status(p.getStatus() != null ? p.getStatus().getValue() : "draft")
                .build();
    }

    private List<CategoryTreeNodeDto> applyFilters(List<CategoryTreeNodeDto> rawList, String query, UUID categoryId, UUID brandId, ProductStatus statusFilter) {
        String q = query != null ? query.trim().toLowerCase() : null;
        boolean hasQuery = q != null && !q.isEmpty();
        boolean hasCatFilter = categoryId != null;
        boolean hasBrandFilter = brandId != null;
        boolean hasStatusFilter = statusFilter != null;

        if (!hasQuery && !hasCatFilter && !hasBrandFilter && !hasStatusFilter) {
            return rawList;
        }

        List<CategoryTreeNodeDto> filteredCategories = new ArrayList<>();
        for (CategoryTreeNodeDto cat : rawList) {
            if (hasCatFilter && !Objects.equals(cat.getId(), categoryId)) {
                continue;
            }
            boolean catMatchesQuery = hasQuery && matchesText(cat.getName(), cat.getCode(), q);

            List<BrandTreeNodeDto> filteredBrands = new ArrayList<>();
            for (BrandTreeNodeDto brand : cat.getBrands()) {
                if (hasBrandFilter && !Objects.equals(brand.getId(), brandId)) {
                    continue;
                }
                boolean brandMatchesQuery = hasQuery && matchesText(brand.getName(), brand.getCode(), q);

                List<ProductGroupTreeNodeDto> filteredGroups = new ArrayList<>();
                for (ProductGroupTreeNodeDto group : brand.getGroups()) {
                    ProductGroupTreeNodeDto filteredGroup = filterGroup(group, q, hasQuery && !catMatchesQuery && !brandMatchesQuery, statusFilter);
                    if (filteredGroup != null) {
                        filteredGroups.add(filteredGroup);
                    }
                }

                if (!filteredGroups.isEmpty() || ((catMatchesQuery || brandMatchesQuery) && !hasStatusFilter)) {
                    int productCount = filteredGroups.stream().mapToInt(ProductGroupTreeNodeDto::getProductCount).sum();
                    filteredBrands.add(BrandTreeNodeDto.builder()
                            .id(brand.getId())
                            .code(brand.getCode())
                            .name(brand.getName())
                            .categoryId(brand.getCategoryId())
                            .groupCount(filteredGroups.size())
                            .productCount(productCount)
                            .groups(filteredGroups)
                            .build());
                }
            }

            List<ProductGroupTreeNodeDto> filteredDirectGroups = new ArrayList<>();
            if (!hasBrandFilter) {
                for (ProductGroupTreeNodeDto group : cat.getDirectGroups()) {
                    ProductGroupTreeNodeDto filteredGroup = filterGroup(group, q, hasQuery && !catMatchesQuery, statusFilter);
                    if (filteredGroup != null) {
                        filteredDirectGroups.add(filteredGroup);
                    }
                }
            }

            if (!filteredBrands.isEmpty() || !filteredDirectGroups.isEmpty() || (catMatchesQuery && !hasBrandFilter && !hasStatusFilter)) {
                int groupCount = filteredBrands.stream().mapToInt(BrandTreeNodeDto::getGroupCount).sum() + filteredDirectGroups.size();
                int productCount = filteredBrands.stream().mapToInt(BrandTreeNodeDto::getProductCount).sum()
                        + filteredDirectGroups.stream().mapToInt(ProductGroupTreeNodeDto::getProductCount).sum();
                filteredCategories.add(CategoryTreeNodeDto.builder()
                        .id(cat.getId())
                        .code(cat.getCode())
                        .name(cat.getName())
                        .isVirtual(cat.isVirtual())
                        .brandCount(filteredBrands.size())
                        .groupCount(groupCount)
                        .productCount(productCount)
                        .brands(filteredBrands)
                        .directGroups(filteredDirectGroups)
                        .build());
            }
        }
        return filteredCategories;
    }

    private ProductGroupTreeNodeDto filterGroup(ProductGroupTreeNodeDto group, String query, boolean filterByQuery, ProductStatus statusFilter) {
        boolean groupMatchesQuery = filterByQuery && matchesText(group.getName(), group.getCode(), query);
        List<TreeProductItemDto> matchingProducts = new ArrayList<>();
        for (TreeProductItemDto item : group.getProducts()) {
            if (statusFilter != null && !statusFilter.getValue().equalsIgnoreCase(item.getStatus())) {
                continue;
            }
            if (filterByQuery && !groupMatchesQuery && !matchesProduct(item, query)) {
                continue;
            }
            matchingProducts.add(item);
        }

        boolean keepGroup = !matchingProducts.isEmpty() || (groupMatchesQuery && statusFilter == null) || (!filterByQuery && statusFilter == null);
        if (!keepGroup) {
            return null;
        }

        return ProductGroupTreeNodeDto.builder()
                .id(group.getId())
                .code(group.getCode())
                .name(group.getName())
                .categoryId(group.getCategoryId())
                .brandId(group.getBrandId())
                .isVirtual(group.isVirtual())
                .productCount(matchingProducts.size())
                .isPriceUnified(group.isPriceUnified())
                .products(matchingProducts)
                .build();
    }

    private ProductTreeStatisticsDto computeStatistics(List<CategoryTreeNodeDto> tree) {
        long categories = 0;
        long brands = 0;
        long groups = 0;
        long products = 0;
        long activeProducts = 0;

        for (CategoryTreeNodeDto cat : tree) {
            if (!cat.isVirtual()) {
                categories++;
            }
            brands += cat.getBrands().size();
            for (BrandTreeNodeDto brand : cat.getBrands()) {
                for (ProductGroupTreeNodeDto group : brand.getGroups()) {
                    if (!group.isVirtual()) {
                        groups++;
                    }
                    products += group.getProducts().size();
                    activeProducts += group.getProducts().stream().filter(p -> "active".equalsIgnoreCase(p.getStatus())).count();
                }
            }
            for (ProductGroupTreeNodeDto group : cat.getDirectGroups()) {
                if (!group.isVirtual()) {
                    groups++;
                }
                products += group.getProducts().size();
                activeProducts += group.getProducts().stream().filter(p -> "active".equalsIgnoreCase(p.getStatus())).count();
            }
        }

        return ProductTreeStatisticsDto.builder()
                .totalCategories(categories)
                .totalBrands(brands)
                .totalGroups(groups)
                .totalProducts(products)
                .activeProductsCount(activeProducts)
                .build();
    }

    private boolean matchesText(String name, String code, String query) {
        return (name != null && name.toLowerCase().contains(query))
                || (code != null && code.toLowerCase().contains(query));
    }

    private boolean matchesProduct(TreeProductItemDto item, String query) {
        return (item.getName() != null && item.getName().toLowerCase().contains(query))
                || (item.getSku() != null && item.getSku().toLowerCase().contains(query));
    }

    private ProductCategory resolveGroupCategory(ProductGroup group) {
        if (group.getCategory() != null) {
            return group.getCategory();
        }
        return group.getBrand() != null ? group.getBrand().getCategory() : null;
    }

    private String validateNodeName(String name, String label) {
        if (name == null || name.trim().isEmpty()) {
            throw new BadRequestException(label + " name is required");
        }
        return name.trim();
    }

    private Map<UUID, List<ProductBarcode>> groupBarcodesByProduct(List<ProductBarcode> barcodes) {
        Map<UUID, List<ProductBarcode>> map = new HashMap<>();
        for (ProductBarcode pb : barcodes) {
            map.computeIfAbsent(pb.getProduct().getId(), k -> new ArrayList<>()).add(pb);
        }
        return map;
    }

    private Map<UUID, BranchProductPrice> mapPricesByProduct(List<BranchProductPrice> prices) {
        Map<UUID, BranchProductPrice> map = new HashMap<>();
        for (BranchProductPrice price : prices) {
            map.put(price.getProduct().getId(), price);
        }
        return map;
    }
}
