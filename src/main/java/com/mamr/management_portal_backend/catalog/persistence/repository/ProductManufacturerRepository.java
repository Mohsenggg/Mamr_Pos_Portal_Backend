package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductManufacturer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductManufacturerRepository extends JpaRepository<ProductManufacturer, UUID> {

    List<ProductManufacturer> findAllByDeletedAtIsNullOrderByNameAsc();

    Optional<ProductManufacturer> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ProductManufacturer> findByNameIgnoreCaseAndDeletedAtIsNull(String name);

    boolean existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(String name, UUID id);
}
