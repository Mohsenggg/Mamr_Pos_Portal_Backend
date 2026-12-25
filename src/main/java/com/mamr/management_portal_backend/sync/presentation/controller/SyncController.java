package com.mamr.management_portal_backend.sync.presentation.controller;

import com.mamr.management_portal_backend.branch.business.security.BranchPrincipal;
import com.mamr.management_portal_backend.sync.business.service.SyncPullService;
import com.mamr.management_portal_backend.sync.business.service.SyncPushService;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncPushRequestDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncPullResponseDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncPushResponseDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sync/v1")
@RequiredArgsConstructor
public class SyncController {

    private final SyncPushService syncPushService;
    private final SyncPullService syncPullService;

    @PostMapping("/push")
    public ResponseEntity<SyncPushResponseDto> push(Authentication authentication, @Valid @RequestBody SyncPushRequestDto request) {
        BranchPrincipal principal = (BranchPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(syncPushService.push(principal, request));
    }

    @GetMapping("/pull")
    public ResponseEntity<SyncPullResponseDto> pull(
            Authentication authentication,
            @RequestParam(defaultValue = "0") long sinceVersion,
            @RequestParam(defaultValue = "200") int limit
    ) {
        BranchPrincipal principal = (BranchPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(syncPullService.pull(principal, sinceVersion, limit));
    }
}
