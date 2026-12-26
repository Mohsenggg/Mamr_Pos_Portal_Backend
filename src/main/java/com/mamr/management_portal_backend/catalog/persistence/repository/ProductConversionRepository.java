package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductConversion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProductConversionRepository extends JpaRepository<ProductConversion, UUID> {

    @Query("SELECT c FROM ProductConversion c JOIN FETCH c.parentProduct WHERE c.childProduct.id = :childProductId")
    List<ProductConversion> findByChildProductIdWithParent(@Param("childProductId") UUID childProductId);

    @Query("SELECT c FROM ProductConversion c JOIN FETCH c.parentProduct WHERE c.childProduct.id IN :childProductIds")
    List<ProductConversion> findByChildProductIdInWithParent(@Param("childProductIds") Collection<UUID> childProductIds);
}
