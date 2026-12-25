package com.mamr.management_portal_backend.branch.persistence.repository;

import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.presentation.dto.request.BranchSearchFilter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class BranchSpecification {

    private BranchSpecification() {
    }

    public static Specification<Branch> withFilters(BranchSearchFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter != null) {
                if (filter.getQuery() != null && !filter.getQuery().trim().isEmpty()) {
                    String pattern = "%" + filter.getQuery().trim().toLowerCase() + "%";
                    Predicate codeMatch = cb.like(cb.lower(root.get("code")), pattern);
                    Predicate nameMatch = cb.like(cb.lower(root.get("name")), pattern);
                    predicates.add(cb.or(codeMatch, nameMatch));
                }
                if (filter.getStatus() != null) {
                    predicates.add(cb.equal(root.get("status"), filter.getStatus()));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
