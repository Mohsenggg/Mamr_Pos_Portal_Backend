package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductBrand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductBrandRepository extends JpaRepository<ProductBrand, UUID> {

    @Query("SELECT b FROM ProductBrand b LEFT JOIN FETCH b.category WHERE b.deletedAt IS NULL ORDER BY b.name ASC")
    List<ProductBrand> findAllActiveWithCategory();

    Optional<ProductBrand> findByIdAndDeletedAtIsNull(UUID id);

    List<ProductBrand> findByCategoryIdAndDeletedAtIsNullOrderByNameAsc(UUID categoryId);

    Optional<ProductBrand> findByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    boolean existsByNameIgnoreCaseAndCategoryIdAndDeletedAtIsNull(String name, UUID categoryId);

    boolean existsByNameIgnoreCaseAndCategoryIdAndDeletedAtIsNullAndIdNot(String name, UUID categoryId, UUID id);

    boolean existsByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByCodeIgnoreCaseAndDeletedAtIsNullAndIdNot(String code, UUID id);

    @Query("SELECT b FROM ProductBrand b WHERE b.category.id = :categoryId AND b.deletedAt IS NULL")
    List<ProductBrand> findActiveByCategoryId(@Param("categoryId") UUID categoryId);

    long countByDeletedAtIsNull();
}
