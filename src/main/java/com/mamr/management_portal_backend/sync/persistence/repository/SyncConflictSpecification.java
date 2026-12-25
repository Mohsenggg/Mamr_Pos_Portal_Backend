package com.mamr.management_portal_backend.sync.persistence.repository;

import com.mamr.management_portal_backend.sync.persistence.model.SyncConflict;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncConflictSearchFilter;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class SyncConflictSpecification {

    private SyncConflictSpecification() {
    }

    public static Specification<SyncConflict> withFilters(SyncConflictSearchFilter filter) {
        return (root, query, cb) -> {
            if (Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("branch", JoinType.INNER);
            }

            List<Predicate> predicates = new ArrayList<>();
            if (filter != null) {
                if (filter.getBranchId() != null) {
                    predicates.add(cb.equal(root.get("branch").get("id"), filter.getBranchId()));
                }
                if (filter.getStatus() != null) {
                    predicates.add(cb.equal(root.get("status"), filter.getStatus()));
                }
                if (filter.getConflictType() != null) {
                    predicates.add(cb.equal(root.get("conflictType"), filter.getConflictType()));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
