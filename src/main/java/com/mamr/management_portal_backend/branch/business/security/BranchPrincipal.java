package com.mamr.management_portal_backend.branch.business.security;

import lombok.Getter;

import java.util.UUID;

@Getter
public class BranchPrincipal {

    private final UUID branchId;
    private final String branchCode;
    private final String appVersion;

    public BranchPrincipal(UUID branchId, String branchCode, String appVersion) {
        this.branchId = branchId;
        this.branchCode = branchCode;
        this.appVersion = appVersion;
    }
}
