package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductCategoryRepository extends JpaRepository<ProductCategory, UUID> {

    List<ProductCategory> findAllByDeletedAtIsNullOrderByNameAsc();

    Optional<ProductCategory> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ProductCategory> findByNameIgnoreCaseAndDeletedAtIsNull(String name);

    Optional<ProductCategory> findByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByIdAndDeletedAtIsNull(UUID id);

    boolean existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(String name, UUID id);

    boolean existsByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(String code, UUID id);

    long countByDeletedAtIsNull();
}
