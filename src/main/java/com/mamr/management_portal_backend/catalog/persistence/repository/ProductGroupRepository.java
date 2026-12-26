package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductGroupRepository extends JpaRepository<ProductGroup, UUID> {

    @Query("SELECT g FROM ProductGroup g LEFT JOIN FETCH g.brand LEFT JOIN FETCH g.category WHERE g.deletedAt IS NULL ORDER BY g.name ASC")
    List<ProductGroup> findAllActiveWithBrandAndCategory();

    Optional<ProductGroup> findByIdAndDeletedAtIsNull(UUID id);

    List<ProductGroup> findByBrandIdAndDeletedAtIsNullOrderByNameAsc(UUID brandId);

    List<ProductGroup> findByCategoryIdAndBrandIsNullAndDeletedAtIsNullOrderByNameAsc(UUID categoryId);

    Optional<ProductGroup> findByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByIdAndDeletedAtIsNull(UUID id);

    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    boolean existsByBrandIdAndDeletedAtIsNull(UUID brandId);

    boolean existsByNameIgnoreCaseAndBrandIdAndDeletedAtIsNull(String name, UUID brandId);

    boolean existsByNameIgnoreCaseAndBrandIdAndDeletedAtIsNullAndIdNot(String name, UUID brandId, UUID id);

    boolean existsByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNull(String name, UUID categoryId);

    boolean existsByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNullAndIdNot(String name, UUID categoryId, UUID id);

    boolean existsByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(String code, UUID id);

    @Query("SELECT g FROM ProductGroup g WHERE g.brand.id = :brandId AND g.deletedAt IS NULL")
    List<ProductGroup> findActiveByBrandId(@Param("brandId") UUID brandId);

    long countByDeletedAtIsNull();
}
