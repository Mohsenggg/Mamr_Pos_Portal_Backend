package com.mamr.management_portal_backend.catalog.persistence.repository;

import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductSearchFilter;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class ProductSpecification {

    private ProductSpecification() {
    }

    public static Specification<Product> withFilters(ProductSearchFilter filter) {
        return (root, query, cb) -> {
            if (Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("category", JoinType.LEFT);
                root.fetch("manufacturer", JoinType.LEFT);
                root.fetch("productGroup", JoinType.LEFT);
            }

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (filter != null) {
                if (filter.getQuery() != null && !filter.getQuery().trim().isEmpty()) {
                    String pattern = "%" + filter.getQuery().trim().toLowerCase() + "%";
                    Predicate nameMatch = cb.like(cb.lower(root.get("name")), pattern);
                    Predicate codeMatch = cb.like(cb.lower(cb.coalesce(root.get("code"), "")), pattern);

                    Subquery<ProductBarcode> barcodeSubquery = query.subquery(ProductBarcode.class);
                    Root<ProductBarcode> barcodeRoot = barcodeSubquery.from(ProductBarcode.class);
                    barcodeSubquery.select(barcodeRoot).where(
                            cb.equal(barcodeRoot.get("product"), root),
                            cb.isNull(barcodeRoot.get("deletedAt")),
                            cb.like(cb.lower(barcodeRoot.get("barcode")), pattern)
                    );

                    predicates.add(cb.or(nameMatch, codeMatch, cb.exists(barcodeSubquery)));
                }

                if (filter.getCategoryId() != null) {
                    predicates.add(cb.equal(root.get("category").get("id"), filter.getCategoryId()));
                }

                if (filter.getManufacturerId() != null) {
                    predicates.add(cb.equal(root.get("manufacturer").get("id"), filter.getManufacturerId()));
                }

                if (filter.getSupplierId() != null) {
                    Join<Object, Object> supplierJoin = root.join("suppliers", JoinType.INNER);
                    predicates.add(cb.equal(supplierJoin.get("id"), filter.getSupplierId()));
                }

                if (filter.getProductGroupId() != null) {
                    predicates.add(cb.equal(root.get("productGroup").get("id"), filter.getProductGroupId()));
                }

                if (filter.getStatus() != null) {
                    predicates.add(cb.equal(root.get("status"), filter.getStatus()));
                }
            }

            query.distinct(true);
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
