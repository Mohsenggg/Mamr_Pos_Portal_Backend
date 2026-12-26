package com.mamr.management_portal_backend.catalog.business.service;

import com.mamr.management_portal_backend.catalog.business.event.PortalCatalogChangeEvent;
import com.mamr.management_portal_backend.catalog.business.mapper.CatalogMapper;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductConversion;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductMaterial;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductSupplier;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBarcodeRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductCategoryRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductConversionRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductManufacturerRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductSpecification;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductSupplierRepository;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductManageSaveRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductSearchFilter;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductIdResponse;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductListItemDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductManageDetailDto;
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
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CatalogProductService {

    private static final int DEFAULT_PAGE_SIZE = 100;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "updatedAt", "name", "code", "baseSellingPrice", "baseBuyingPrice", "status");

    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final ProductConversionRepository productConversionRepository;
    private final ProductCategoryRepository categoryRepository;
    private final ProductManufacturerRepository manufacturerRepository;
    private final ProductSupplierRepository supplierRepository;
    private final ProductGroupRepository productGroupRepository;
    private final BranchProductPriceRepository branchProductPriceRepository;
    private final CatalogMapper catalogMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final ChangeLogRecorder changeLogRecorder;

    // Product read operations

    @Transactional(readOnly = true)
    public PageResponseDto<ProductListItemDto> listProducts(ProductSearchFilter filter, Pageable pageable) {
        Pageable normalized = PaginationUtils.normalize(pageable, DEFAULT_PAGE_SIZE, DEFAULT_SORT, ALLOWED_SORT_FIELDS);
        Page<Product> page = productRepository.findAll(ProductSpecification.withFilters(filter), normalized);

        List<UUID> productIds = page.getContent().stream().map(Product::getId).toList();
        if (productIds.isEmpty()) {
            return PageResponseDto.from(page, product -> catalogMapper.toListItemDto(product, List.of()));
        }

        Map<UUID, List<ProductBarcode>> barcodesByProduct = groupBarcodesByProduct(productBarcodeRepository.findActiveByProductIds(productIds));
        return PageResponseDto.from(page, product -> catalogMapper.toListItemDto(product, barcodesByProduct.getOrDefault(product.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public ProductManageDetailDto getById(UUID id) {
        Product product = productRepository.findDetailedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));

        List<ProductBarcode> activeBarcodes = productBarcodeRepository.findActiveByProductId(id);
        List<ProductConversion> conversions = productConversionRepository.findByChildProductIdWithParent(id);

        return catalogMapper.toManageDetailDto(product, activeBarcodes, conversions, product.getMaterials(), product.getSuppliers());
    }

    // Product write operations

    @Transactional
    public ProductIdResponse createProduct(ProductManageSaveRequest request) {
        validateManageRequest(null, request);

        BigDecimal baseBuying = PricingCalculator.normalizeMoney(request.getBuyingPrice());
        BigDecimal baseSelling = PricingCalculator.normalizeMoney(request.getSellingPrice());
        BigDecimal expectedMarkup = PricingCalculator.calculateMarkupPercentage(baseBuying, baseSelling);
        Instant now = Instant.now();

        Product product = Product.builder()
                .id(UuidV7Generator.next())
                .code(normalizeNullable(request.getCode()))
                .name(request.getName().trim())
                .type(request.getType() != null ? request.getType() : ProductType.INVENTORY)
                .status(request.getStatus() != null ? request.getStatus() : ProductStatus.ACTIVE)
                .baseBuyingPrice(baseBuying)
                .baseSellingPrice(baseSelling)
                .expectedMarkupPercentage(expectedMarkup)
                .minStockLevel(PricingCalculator.normalizeNullableQuantity(request.getMinStockLevel()))
                .maxStockLevel(PricingCalculator.normalizeNullableQuantity(request.getMaxStockLevel()))
                .imageUrl(normalizeNullable(request.getImageUrl()))
                .catalogRevision(1L)
                .build();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);

        applyReferences(product, request);
        product.getBarcodes().addAll(buildNewBarcodes(product, request.getBarcodes(), now));
        product.getSuppliers().addAll(resolveSuppliers(request.getSupplierIds()));

        if (Boolean.TRUE.equals(request.getHasConversion())) {
            product.getConversions().addAll(buildConversions(product, request.getConversions()));
        }
        if (Boolean.TRUE.equals(request.getHasMaterials())) {
            product.getMaterials().addAll(buildMaterials(product, request.getMaterials()));
        }

        Product saved = productRepository.saveAndFlush(product);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.productUpserted(saved.getId(), now));
        return new ProductIdResponse(saved.getId());
    }

    @Transactional
    public ProductIdResponse updateProduct(UUID id, ProductManageSaveRequest request, boolean propagateGroupSellingPrice) {
        Product product = productRepository.findDetailedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        validateManageRequest(id, request);

        BigDecimal previousBuying = PricingCalculator.normalizeMoney(product.getBaseBuyingPrice());
        BigDecimal previousSelling = PricingCalculator.normalizeMoney(product.getBaseSellingPrice());
        BigDecimal previousMarkup = product.getExpectedMarkupPercentage() != null
                ? PricingCalculator.normalizeMoney(product.getExpectedMarkupPercentage())
                : PricingCalculator.ZERO_MONEY;

        Instant now = Instant.now();

        product.setCode(normalizeNullable(request.getCode()));
        product.setName(request.getName().trim());
        if (request.getType() != null) {
            product.setType(request.getType());
        }
        if (request.getStatus() != null) {
            product.setStatus(request.getStatus());
        }
        product.setMinStockLevel(PricingCalculator.normalizeNullableQuantity(request.getMinStockLevel()));
        product.setMaxStockLevel(PricingCalculator.normalizeNullableQuantity(request.getMaxStockLevel()));
        product.setImageUrl(normalizeNullable(request.getImageUrl()));

        // Apply baseBuyingPrice and baseSellingPrice recalculation rules for this product only
        boolean buyingPriceChanged = false;
        BigDecimal effectiveBuying = previousBuying;
        if (request.getBuyingPrice() != null) {
            BigDecimal submittedBuying = PricingCalculator.normalizeMoney(request.getBuyingPrice());
            if (submittedBuying.compareTo(previousBuying) != 0) {
                buyingPriceChanged = true;
                effectiveBuying = submittedBuying;
                product.setBaseBuyingPrice(submittedBuying);
            }
        }

        if (buyingPriceChanged) {
            boolean explicitNewSelling = !Boolean.TRUE.equals(request.getRecalculateSellingPriceFromMarkup())
                    && request.getSellingPrice() != null
                    && PricingCalculator.normalizeMoney(request.getSellingPrice()).compareTo(previousSelling) != 0;

            if (explicitNewSelling) {
                BigDecimal newSelling = PricingCalculator.normalizeMoney(request.getSellingPrice());
                product.setBaseSellingPrice(newSelling);
                product.setExpectedMarkupPercentage(PricingCalculator.calculateMarkupPercentage(effectiveBuying, newSelling));
            } else {
                BigDecimal recalculatedSelling = PricingCalculator.recalculateSellingPrice(effectiveBuying, previousMarkup);
                product.setBaseSellingPrice(recalculatedSelling);
                product.setExpectedMarkupPercentage(previousMarkup);
            }
        } else if (request.getSellingPrice() != null) {
            BigDecimal submittedSelling = PricingCalculator.normalizeMoney(request.getSellingPrice());
            if (submittedSelling.compareTo(previousSelling) != 0) {
                product.setBaseSellingPrice(submittedSelling);
                product.setExpectedMarkupPercentage(PricingCalculator.calculateMarkupPercentage(effectiveBuying, submittedSelling));
            }
        }

        applyReferences(product, request);
        replaceBarcodes(product, request.getBarcodes(), now);
        replaceSuppliers(product, request.getSupplierIds());

        product.getConversions().clear();
        if (Boolean.TRUE.equals(request.getHasConversion())) {
            product.getConversions().addAll(buildConversions(product, request.getConversions()));
        }

        product.getMaterials().clear();
        if (Boolean.TRUE.equals(request.getHasMaterials())) {
            product.getMaterials().addAll(buildMaterials(product, request.getMaterials()));
        }

        product.setCatalogRevision(product.getCatalogRevision() + 1L);
        product.setUpdatedAt(now);

        Product saved = productRepository.saveAndFlush(product);

        List<BranchProductPrice> updatedOverrides = buyingPriceChanged
                ? recalculateCustomBranchPrices(saved, effectiveBuying, previousMarkup, now)
                : List.of();

        List<Product> updatedSiblings = (propagateGroupSellingPrice && saved.getProductGroup() != null && saved.getProductGroup().isPriceUnified())
                ? propagateBaseSellingPriceToUnifiedSiblings(saved.getProductGroup().getId(), saved.getId(), saved.getBaseSellingPrice(), now)
                : List.of();

        // Batch-record change logs at the end of the transaction to minimize advisory lock hold duration
        List<Product> productsToLog = new ArrayList<>(1 + updatedSiblings.size());
        productsToLog.add(saved);
        productsToLog.addAll(updatedSiblings);
        changeLogRecorder.appendProductUpsertsBatch(productsToLog, now);
        changeLogRecorder.appendBranchPriceChangesBatch(updatedOverrides, "UPSERT", now);

        return new ProductIdResponse(saved.getId());
    }

    @Transactional
    public void deleteProduct(UUID id) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        Instant now = Instant.now();

        product.setDeletedAt(now);
        product.setStatus(ProductStatus.DELETED);
        product.setCatalogRevision(product.getCatalogRevision() + 1L);
        product.setUpdatedAt(now);

        for (ProductBarcode barcode : productBarcodeRepository.findActiveByProductId(id)) {
            barcode.setDeletedAt(now);
            barcode.setPrimary(false);
            barcode.setUpdatedAt(now);
            productBarcodeRepository.save(barcode);
        }

        productRepository.saveAndFlush(product);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.productSoftDeleted(product.getId(), now));
    }

    // Buying-price cascade and opt-in unified sibling propagation helpers

    private List<BranchProductPrice> recalculateCustomBranchPrices(Product product, BigDecimal newBuyingPrice, BigDecimal fallbackMarkup, Instant now) {
        List<BranchProductPrice> activeOverrides = branchProductPriceRepository.findActiveByProductId(product.getId());
        if (activeOverrides.isEmpty()) {
            return List.of();
        }
        for (BranchProductPrice bpp : activeOverrides) {
            BigDecimal markup = bpp.getExpectedMarkupPercentage() != null
                    ? bpp.getExpectedMarkupPercentage()
                    : (product.getExpectedMarkupPercentage() != null ? product.getExpectedMarkupPercentage() : fallbackMarkup);
            BigDecimal recalculatedSelling = PricingCalculator.recalculateSellingPrice(newBuyingPrice, markup);
            bpp.setSellingPrice(recalculatedSelling);
            bpp.setPriceVersion(bpp.getPriceVersion() + 1L);
            bpp.setUpdatedAt(now);
        }
        return branchProductPriceRepository.saveAllAndFlush(activeOverrides);
    }

    private List<Product> propagateBaseSellingPriceToUnifiedSiblings(UUID groupId, UUID excludeProductId, BigDecimal targetSellingPrice, Instant now) {
        BigDecimal normalizedSelling = PricingCalculator.normalizeMoney(targetSellingPrice);
        List<Product> siblings = productRepository.findByProductGroupIdAndDeletedAtIsNull(groupId).stream()
                .filter(sibling -> !sibling.getId().equals(excludeProductId))
                .toList();
        if (siblings.isEmpty()) {
            return List.of();
        }
        for (Product sibling : siblings) {
            sibling.setBaseSellingPrice(normalizedSelling);
            sibling.setExpectedMarkupPercentage(PricingCalculator.calculateMarkupPercentage(sibling.getBaseBuyingPrice(), normalizedSelling));
            sibling.setCatalogRevision(sibling.getCatalogRevision() + 1L);
            sibling.setUpdatedAt(now);
        }
        return productRepository.saveAllAndFlush(siblings);
    }

    // Validation helpers

    private void validateManageRequest(UUID productId, ProductManageSaveRequest request) {
        if (request.getStatus() == ProductStatus.DELETED) {
            throw new BadRequestException("Use DELETE /api/catalog/products/{id} to delete a product");
        }

        String normalizedCode = normalizeNullable(request.getCode());
        if (normalizedCode != null) {
            productRepository.findByCodeIgnoreCaseAndDeletedAtIsNull(normalizedCode).ifPresent(existing -> {
                if (productId == null || !existing.getId().equals(productId)) {
                    throw new ConflictException("Product code already exists: " + normalizedCode);
                }
            });
        }

        if (request.getBarcodes() == null || request.getBarcodes().isEmpty()) {
            throw new BadRequestException("At least one barcode is required");
        }

        long primaryCount = request.getBarcodes().stream().filter(ProductManageSaveRequest.BarcodeInput::isPrimary).count();
        if (primaryCount != 1) {
            throw new BadRequestException("Exactly one primary barcode is required");
        }

        Set<String> seenBarcodes = new HashSet<>();
        for (ProductManageSaveRequest.BarcodeInput input : request.getBarcodes()) {
            String value = input.getBarcode().trim();
            if (!seenBarcodes.add(value)) {
                throw new BadRequestException("Duplicate barcode in request: " + value);
            }
            productBarcodeRepository.findActiveByBarcode(value).ifPresent(existing -> {
                boolean belongsToSameProduct = productId != null && existing.getProduct().getId().equals(productId);
                if (!belongsToSameProduct) {
                    throw new ConflictException("Barcode already exists: " + value);
                }
            });
        }

        if (Boolean.TRUE.equals(request.getHasConversion()) && request.getConversions() != null) {
            for (ProductManageSaveRequest.ConversionInput conversion : request.getConversions()) {
                if (productId != null && productId.equals(conversion.getParentProductId())) {
                    throw new BadRequestException("A product cannot convert from itself");
                }
                if (productId != null && createsConversionCycle(productId, conversion.getParentProductId())) {
                    throw new BadRequestException("Circular product conversion detected");
                }
            }
        }

        if (Boolean.TRUE.equals(request.getHasMaterials()) && request.getMaterials() != null && productId != null) {
            for (ProductManageSaveRequest.MaterialInput material : request.getMaterials()) {
                if (productId.equals(material.getProductId())) {
                    throw new BadRequestException("A product cannot reference itself as a material");
                }
            }
        }
    }

    private boolean createsConversionCycle(UUID childProductId, UUID proposedParentId) {
        Set<UUID> visited = new HashSet<>();
        Queue<UUID> queue = new LinkedList<>();
        queue.add(proposedParentId);
        while (!queue.isEmpty()) {
            UUID current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            for (ProductConversion parentConv : productConversionRepository.findByChildProductIdWithParent(current)) {
                UUID ancestorId = parentConv.getParentProduct().getId();
                if (ancestorId.equals(childProductId)) {
                    return true;
                }
                queue.add(ancestorId);
            }
        }
        return false;
    }

    // Entity assembly helpers

    private void applyReferences(Product product, ProductManageSaveRequest request) {
        if (request.getProductGroupId() != null) {
            ProductGroup group = productGroupRepository.findByIdAndDeletedAtIsNull(request.getProductGroupId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product group not found: " + request.getProductGroupId()));
            product.setProductGroup(group);
            if (group.getCategory() != null) {
                product.setCategory(group.getCategory());
            } else if (group.getBrand() != null && group.getBrand().getCategory() != null) {
                product.setCategory(group.getBrand().getCategory());
            } else if (request.getCategoryId() != null) {
                product.setCategory(categoryRepository.findByIdAndDeletedAtIsNull(request.getCategoryId())
                        .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + request.getCategoryId())));
            }
        } else {
            product.setProductGroup(null);
            if (request.getCategoryId() != null) {
                product.setCategory(categoryRepository.findByIdAndDeletedAtIsNull(request.getCategoryId())
                        .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + request.getCategoryId())));
            } else {
                product.setCategory(null);
            }
        }

        if (request.getManufacturerId() != null) {
            product.setManufacturer(manufacturerRepository.findByIdAndDeletedAtIsNull(request.getManufacturerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Manufacturer not found: " + request.getManufacturerId())));
        } else {
            product.setManufacturer(null);
        }
    }

    private List<ProductBarcode> buildNewBarcodes(Product product, List<ProductManageSaveRequest.BarcodeInput> inputs, Instant now) {
        List<ProductBarcode> list = new ArrayList<>(inputs.size());
        for (ProductManageSaveRequest.BarcodeInput input : inputs) {
            list.add(ProductBarcode.builder()
                    .id(UuidV7Generator.next())
                    .product(product)
                    .barcode(input.getBarcode().trim())
                    .isPrimary(input.isPrimary())
                    .updatedAt(now)
                    .build());
        }
        return list;
    }

    private void replaceBarcodes(Product product, List<ProductManageSaveRequest.BarcodeInput> inputs, Instant now) {
        List<ProductBarcode> existingActive = productBarcodeRepository.findActiveByProductId(product.getId());
        Map<String, ProductBarcode> activeByCode = new HashMap<>();
        for (ProductBarcode pb : existingActive) {
            activeByCode.put(pb.getBarcode(), pb);
        }

        Set<String> incomingCodes = new HashSet<>();
        for (ProductManageSaveRequest.BarcodeInput input : inputs) {
            incomingCodes.add(input.getBarcode().trim());
        }

        // Soft-delete removed barcodes and flush first to satisfy active partial unique index
        boolean softDeletedAny = false;
        for (ProductBarcode pb : existingActive) {
            if (!incomingCodes.contains(pb.getBarcode())) {
                pb.setDeletedAt(now);
                pb.setPrimary(false);
                pb.setUpdatedAt(now);
                productBarcodeRepository.save(pb);
                softDeletedAny = true;
            }
        }
        if (softDeletedAny) {
            productBarcodeRepository.flush();
        }

        for (ProductManageSaveRequest.BarcodeInput input : inputs) {
            String code = input.getBarcode().trim();
            ProductBarcode existing = activeByCode.get(code);
            if (existing != null) {
                existing.setPrimary(input.isPrimary());
                existing.setUpdatedAt(now);
                productBarcodeRepository.save(existing);
            } else {
                ProductBarcode created = ProductBarcode.builder()
                        .id(UuidV7Generator.next())
                        .product(product)
                        .barcode(code)
                        .isPrimary(input.isPrimary())
                        .updatedAt(now)
                        .build();
                productBarcodeRepository.save(created);
            }
        }
    }

    private List<ProductSupplier> resolveSuppliers(List<UUID> supplierIds) {
        if (supplierIds == null || supplierIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<ProductSupplier> suppliers = new ArrayList<>();
        for (UUID supplierId : supplierIds.stream().distinct().toList()) {
            ProductSupplier supplier = supplierRepository.findByIdAndDeletedAtIsNull(supplierId)
                    .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + supplierId));
            suppliers.add(supplier);
        }
        return suppliers;
    }

    private void replaceSuppliers(Product product, List<UUID> supplierIds) {
        product.getSuppliers().clear();
        product.getSuppliers().addAll(resolveSuppliers(supplierIds));
    }

    private List<ProductConversion> buildConversions(Product childProduct, List<ProductManageSaveRequest.ConversionInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return List.of();
        }
        List<ProductConversion> list = new ArrayList<>(inputs.size());
        for (ProductManageSaveRequest.ConversionInput input : inputs) {
            Product parent = productRepository.findByIdAndDeletedAtIsNull(input.getParentProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent product not found: " + input.getParentProductId()));
            list.add(ProductConversion.builder()
                    .id(UuidV7Generator.next())
                    .parentProduct(parent)
                    .childProduct(childProduct)
                    .parentQuantity(input.getParentQuantity())
                    .childQuantity(input.getChildQuantity())
                    .isDefault(input.isDefault())
                    .build());
        }
        return list;
    }

    private List<ProductMaterial> buildMaterials(Product product, List<ProductManageSaveRequest.MaterialInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return List.of();
        }
        List<ProductMaterial> list = new ArrayList<>(inputs.size());
        for (ProductManageSaveRequest.MaterialInput input : inputs) {
            Product materialProduct = productRepository.findByIdAndDeletedAtIsNull(input.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Material product not found: " + input.getProductId()));
            list.add(ProductMaterial.builder()
                    .id(UuidV7Generator.next())
                    .product(product)
                    .materialProduct(materialProduct)
                    .quantity(PricingCalculator.normalizeQuantity(input.getQuantity()))
                    .build());
        }
        return list;
    }

    private Map<UUID, List<ProductBarcode>> groupBarcodesByProduct(List<ProductBarcode> barcodes) {
        Map<UUID, List<ProductBarcode>> map = new HashMap<>();
        for (ProductBarcode pb : barcodes) {
            map.computeIfAbsent(pb.getProduct().getId(), k -> new ArrayList<>()).add(pb);
        }
        return map;
    }

    private String normalizeNullable(String value) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : null;
    }
}
