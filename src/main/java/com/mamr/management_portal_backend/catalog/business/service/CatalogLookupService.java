package com.mamr.management_portal_backend.catalog.business.service;

import com.mamr.management_portal_backend.catalog.business.event.PortalCatalogChangeEvent;
import com.mamr.management_portal_backend.catalog.business.mapper.CatalogMapper;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductManufacturer;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductSupplier;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductBrandRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductCategoryRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductManufacturerRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductSupplierRepository;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.CreateReferenceDataRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ReferenceItemDto;
import com.mamr.management_portal_backend.common.business.exception.ConflictException;
import com.mamr.management_portal_backend.common.business.exception.ResourceNotFoundException;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CatalogLookupService {

    private final ProductCategoryRepository categoryRepository;
    private final ProductBrandRepository brandRepository;
    private final ProductGroupRepository productGroupRepository;
    private final ProductManufacturerRepository manufacturerRepository;
    private final ProductSupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final CatalogMapper catalogMapper;
    private final ApplicationEventPublisher eventPublisher;

    // Categories

    @Transactional(readOnly = true)
    public List<ReferenceItemDto> getCategories() {
        return categoryRepository.findAllByDeletedAtIsNullOrderByNameAsc().stream()
                .map(catalogMapper::toReferenceItem)
                .toList();
    }

    @Transactional
    public ReferenceItemDto createCategory(CreateReferenceDataRequest request) {
        String name = request.getName().trim();
        if (categoryRepository.findByNameIgnoreCaseAndDeletedAtIsNull(name).isPresent()) {
            throw new ConflictException("Category already exists: " + name);
        }
        String code = normalizeNullable(request.getCode());
        if (code != null && categoryRepository.existsByCodeIgnoreCaseAndDeletedAtIsNull(code)) {
            throw new ConflictException("Category code already exists: " + code);
        }

        Instant now = Instant.now();
        ProductCategory saved = categoryRepository.saveAndFlush(ProductCategory.builder()
                .id(UuidV7Generator.next())
                .name(name)
                .code(code)
                .updatedAt(now)
                .build());

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("CATEGORY", saved.getId(), now));
        return catalogMapper.toReferenceItem(saved);
    }

    @Transactional
    public ReferenceItemDto updateCategory(UUID id, CreateReferenceDataRequest request) {
        ProductCategory category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
        String name = request.getName().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(name, id)) {
            throw new ConflictException("Category already exists: " + name);
        }
        String code = normalizeNullable(request.getCode());
        if (code != null && categoryRepository.existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(code, id)) {
            throw new ConflictException("Category code already exists: " + code);
        }

        Instant now = Instant.now();
        category.setName(name);
        if (request.getCode() != null) {
            category.setCode(code);
        }
        category.setUpdatedAt(now);
        ProductCategory saved = categoryRepository.saveAndFlush(category);

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("CATEGORY", saved.getId(), now));
        return catalogMapper.toReferenceItem(saved);
    }

    @Transactional
    public void deleteCategory(UUID id) {
        ProductCategory category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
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

    // Manufacturers

    @Transactional(readOnly = true)
    public List<ReferenceItemDto> getManufacturers() {
        return manufacturerRepository.findAllByDeletedAtIsNullOrderByNameAsc().stream()
                .map(catalogMapper::toReferenceItem)
                .toList();
    }

    @Transactional
    public ReferenceItemDto createManufacturer(CreateReferenceDataRequest request) {
        String name = request.getName().trim();
        if (manufacturerRepository.findByNameIgnoreCaseAndDeletedAtIsNull(name).isPresent()) {
            throw new ConflictException("Manufacturer already exists: " + name);
        }

        Instant now = Instant.now();
        ProductManufacturer saved = manufacturerRepository.saveAndFlush(ProductManufacturer.builder()
                .id(UuidV7Generator.next())
                .name(name)
                .updatedAt(now)
                .build());

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("MANUFACTURER", saved.getId(), now));
        return catalogMapper.toReferenceItem(saved);
    }

    @Transactional
    public ReferenceItemDto updateManufacturer(UUID id, CreateReferenceDataRequest request) {
        ProductManufacturer manufacturer = manufacturerRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Manufacturer not found: " + id));
        String name = request.getName().trim();
        if (manufacturerRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(name, id)) {
            throw new ConflictException("Manufacturer already exists: " + name);
        }

        Instant now = Instant.now();
        manufacturer.setName(name);
        manufacturer.setUpdatedAt(now);
        ProductManufacturer saved = manufacturerRepository.saveAndFlush(manufacturer);

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("MANUFACTURER", saved.getId(), now));
        return catalogMapper.toReferenceItem(saved);
    }

    @Transactional
    public void deleteManufacturer(UUID id) {
        ProductManufacturer manufacturer = manufacturerRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Manufacturer not found: " + id));
        if (productRepository.existsByManufacturerIdAndDeletedAtIsNull(id)) {
            throw new ConflictException("Cannot delete Manufacturer assigned to active products");
        }

        Instant now = Instant.now();
        manufacturer.setDeletedAt(now);
        manufacturer.setUpdatedAt(now);
        manufacturerRepository.saveAndFlush(manufacturer);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("MANUFACTURER", manufacturer.getId(), now));
    }

    // Suppliers

    @Transactional(readOnly = true)
    public List<ReferenceItemDto> getSuppliers() {
        return supplierRepository.findAllByDeletedAtIsNullOrderByNameAsc().stream()
                .map(catalogMapper::toReferenceItem)
                .toList();
    }

    @Transactional
    public ReferenceItemDto createSupplier(CreateReferenceDataRequest request) {
        String name = request.getName().trim();
        if (supplierRepository.findByNameIgnoreCaseAndDeletedAtIsNull(name).isPresent()) {
            throw new ConflictException("Supplier already exists: " + name);
        }

        Instant now = Instant.now();
        ProductSupplier saved = supplierRepository.saveAndFlush(ProductSupplier.builder()
                .id(UuidV7Generator.next())
                .name(name)
                .updatedAt(now)
                .build());

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("SUPPLIER", saved.getId(), now));
        return catalogMapper.toReferenceItem(saved);
    }

    @Transactional
    public ReferenceItemDto updateSupplier(UUID id, CreateReferenceDataRequest request) {
        ProductSupplier supplier = supplierRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + id));
        String name = request.getName().trim();
        if (supplierRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(name, id)) {
            throw new ConflictException("Supplier already exists: " + name);
        }

        Instant now = Instant.now();
        supplier.setName(name);
        supplier.setUpdatedAt(now);
        ProductSupplier saved = supplierRepository.saveAndFlush(supplier);

        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("SUPPLIER", saved.getId(), now));
        return catalogMapper.toReferenceItem(saved);
    }

    @Transactional
    public void deleteSupplier(UUID id) {
        ProductSupplier supplier = supplierRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + id));
        if (productRepository.existsBySupplierIdAndDeletedAtIsNull(id)) {
            throw new ConflictException("Cannot delete Supplier linked to active products");
        }

        Instant now = Instant.now();
        supplier.setDeletedAt(now);
        supplier.setUpdatedAt(now);
        supplierRepository.saveAndFlush(supplier);
        eventPublisher.publishEvent(PortalCatalogChangeEvent.hierarchyUpserted("SUPPLIER", supplier.getId(), now));
    }

    private String normalizeNullable(String value) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : null;
    }
}
