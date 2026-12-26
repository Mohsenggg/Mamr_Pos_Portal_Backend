package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByIdAndDeletedAtIsNull(UUID id);

    Optional<Product> findByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    boolean existsByProductGroupIdAndDeletedAtIsNull(UUID productGroupId);

    boolean existsByManufacturerIdAndDeletedAtIsNull(UUID manufacturerId);

    @Query("SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END FROM Product p JOIN p.suppliers s WHERE s.id = :supplierId AND p.deletedAt IS NULL")
    boolean existsBySupplierIdAndDeletedAtIsNull(@Param("supplierId") UUID supplierId);

    List<Product> findByProductGroupIdAndDeletedAtIsNull(UUID productGroupId);

    Page<Product> findByProductGroupIdAndDeletedAtIsNull(UUID productGroupId, Pageable pageable);

    List<Product> findAllByIdInAndDeletedAtIsNull(Collection<UUID> ids);

    List<Product> findByProductGroupIdInAndDeletedAtIsNull(Collection<UUID> groupIds);

    @Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.category LEFT JOIN FETCH p.manufacturer LEFT JOIN FETCH p.productGroup WHERE p.id = :id AND p.deletedAt IS NULL")
    Optional<Product> findDetailedById(@Param("id") UUID id);

    @Query("SELECT p FROM Product p LEFT JOIN FETCH p.category LEFT JOIN FETCH p.manufacturer LEFT JOIN FETCH p.productGroup WHERE p.deletedAt IS NULL ORDER BY p.name ASC")
    List<Product> findAllActiveForTree();

    long countByDeletedAtIsNull();

    long countByStatusAndDeletedAtIsNull(ProductStatus status);
}
