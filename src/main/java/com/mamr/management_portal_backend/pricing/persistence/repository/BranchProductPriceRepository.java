package com.mamr.management_portal_backend.pricing.persistence.repository;

import com.mamr.management_portal_backend.pricing.persistence.model.BranchProductPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchProductPriceRepository extends JpaRepository<BranchProductPrice, UUID> {

    @Query("SELECT bpp FROM BranchProductPrice bpp JOIN FETCH bpp.branch JOIN FETCH bpp.product WHERE bpp.branch.id = :branchId AND bpp.product.id = :productId")
    Optional<BranchProductPrice> findByBranchIdAndProductId(@Param("branchId") UUID branchId, @Param("productId") UUID productId);

    @Query("SELECT bpp FROM BranchProductPrice bpp JOIN FETCH bpp.branch JOIN FETCH bpp.product WHERE bpp.branch.id = :branchId AND bpp.product.id = :productId AND bpp.deletedAt IS NULL")
    Optional<BranchProductPrice> findActiveByBranchIdAndProductId(@Param("branchId") UUID branchId, @Param("productId") UUID productId);

    @Query("SELECT bpp FROM BranchProductPrice bpp JOIN FETCH bpp.branch JOIN FETCH bpp.product WHERE bpp.product.id = :productId AND bpp.deletedAt IS NULL")
    List<BranchProductPrice> findActiveByProductId(@Param("productId") UUID productId);

    @Query("SELECT bpp FROM BranchProductPrice bpp JOIN FETCH bpp.branch JOIN FETCH bpp.product WHERE bpp.branch.id = :branchId AND bpp.product.id IN :productIds AND bpp.deletedAt IS NULL")
    List<BranchProductPrice> findActiveByBranchIdAndProductIds(@Param("branchId") UUID branchId, @Param("productIds") Collection<UUID> productIds);

    @Query("SELECT bpp FROM BranchProductPrice bpp JOIN FETCH bpp.branch JOIN FETCH bpp.product WHERE bpp.branch.id IN :branchIds AND bpp.product.id IN :productIds AND bpp.deletedAt IS NULL")
    List<BranchProductPrice> findActiveByBranchIdsAndProductIds(@Param("branchIds") Collection<UUID> branchIds, @Param("productIds") Collection<UUID> productIds);
}
