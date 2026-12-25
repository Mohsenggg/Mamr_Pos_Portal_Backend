package com.mamr.management_portal_backend.catalog.persistence.model;

import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.common.persistence.model.BaseAuditable;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "products")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Product extends BaseAuditable {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", length = 100)
    private String code;

    @Column(name = "name", nullable = false, length = 500)
    private String name;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private ProductType type = ProductType.INVENTORY;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProductStatus status = ProductStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private ProductCategory category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_group_id")
    private ProductGroup productGroup;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manufacturer_id")
    private ProductManufacturer manufacturer;

    @Builder.Default
    @Column(name = "base_buying_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal baseBuyingPrice = new BigDecimal("0.00");

    @Builder.Default
    @Column(name = "base_selling_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal baseSellingPrice = new BigDecimal("0.00");

    @Column(name = "expected_markup_percentage", precision = 10, scale = 2)
    private BigDecimal expectedMarkupPercentage;

    @Column(name = "min_stock_level", precision = 19, scale = 3)
    private BigDecimal minStockLevel;

    @Column(name = "max_stock_level", precision = 19, scale = 3)
    private BigDecimal maxStockLevel;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @Builder.Default
    @Column(name = "catalog_revision", nullable = false)
    private long catalogRevision = 1L;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Builder.Default
    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<ProductBarcode> barcodes = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "childProduct", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<ProductConversion> conversions = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<ProductMaterial> materials = new ArrayList<>();

    @Builder.Default
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "product_supplier_links",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "supplier_id")
    )
    private List<ProductSupplier> suppliers = new ArrayList<>();

    @Override
    protected void onCreate() {
        if (this.id == null) {
            this.id = UuidV7Generator.next();
        }
        if (this.baseBuyingPrice == null) {
            this.baseBuyingPrice = new BigDecimal("0.00");
        }
        if (this.baseSellingPrice == null) {
            this.baseSellingPrice = new BigDecimal("0.00");
        }
        super.onCreate();
    }
}
