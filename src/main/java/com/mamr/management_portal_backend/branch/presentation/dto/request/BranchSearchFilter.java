package com.mamr.management_portal_backend.branch.presentation.dto.request;

import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import lombok.Data;

@Data
public class BranchSearchFilter {

    private String query;
    private BranchStatus status;
}
