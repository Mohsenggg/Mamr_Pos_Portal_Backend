package com.mamr.management_portal_backend.sync.presentation.controller;

import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import com.mamr.management_portal_backend.sync.business.service.SyncConflictService;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncConflictSearchFilter;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncConflictDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sync/conflicts")
@RequiredArgsConstructor
public class SyncConflictController {

    private final SyncConflictService syncConflictService;

    @GetMapping
    public ResponseEntity<PageResponseDto<SyncConflictDto>> listConflicts(
            @Valid @ModelAttribute SyncConflictSearchFilter filter,
            @PageableDefault(page = 0, size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(syncConflictService.listConflicts(filter, pageable));
    }
}
