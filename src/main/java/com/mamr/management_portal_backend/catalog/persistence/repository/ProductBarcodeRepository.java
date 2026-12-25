package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductBarcodeRepository extends JpaRepository<ProductBarcode, UUID> {

    @Query("SELECT pb FROM ProductBarcode pb JOIN FETCH pb.product p WHERE pb.barcode = :barcode AND pb.deletedAt IS NULL")
    Optional<ProductBarcode> findActiveByBarcode(@Param("barcode") String barcode);

    @Query("SELECT pb FROM ProductBarcode pb WHERE pb.product.id = :productId AND pb.deletedAt IS NULL ORDER BY pb.isPrimary DESC, pb.barcode ASC")
    List<ProductBarcode> findActiveByProductId(@Param("productId") UUID productId);

    @Query("SELECT pb FROM ProductBarcode pb WHERE pb.deletedAt IS NULL AND pb.product.deletedAt IS NULL ORDER BY pb.isPrimary DESC, pb.barcode ASC")
    List<ProductBarcode> findAllActiveForActiveProducts();

    @Query("SELECT pb FROM ProductBarcode pb WHERE pb.product.id IN :productIds AND pb.deletedAt IS NULL ORDER BY pb.isPrimary DESC, pb.barcode ASC")
    List<ProductBarcode> findActiveByProductIds(@Param("productIds") Collection<UUID> productIds);
}
