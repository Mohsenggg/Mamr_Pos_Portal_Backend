package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductSupplier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductSupplierRepository extends JpaRepository<ProductSupplier, UUID> {

    List<ProductSupplier> findAllByDeletedAtIsNullOrderByNameAsc();

    Optional<ProductSupplier> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ProductSupplier> findByNameIgnoreCaseAndDeletedAtIsNull(String name);

    boolean existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(String name, UUID id);
}
