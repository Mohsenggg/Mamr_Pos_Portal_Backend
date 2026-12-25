package com.mamr.management_portal_backend.branch.presentation.controller;

import com.mamr.management_portal_backend.branch.business.service.BranchService;
import com.mamr.management_portal_backend.branch.presentation.dto.request.BranchSearchFilter;
import com.mamr.management_portal_backend.branch.presentation.dto.request.CreateBranchRequest;
import com.mamr.management_portal_backend.branch.presentation.dto.request.UpdateBranchRequest;
import com.mamr.management_portal_backend.branch.presentation.dto.response.BranchResponseDto;
import com.mamr.management_portal_backend.branch.presentation.dto.response.BranchTokenResponseDto;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;

    @GetMapping
    public ResponseEntity<PageResponseDto<BranchResponseDto>> listBranches(
            @Valid @ModelAttribute BranchSearchFilter filter,
            @PageableDefault(page = 0, size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(branchService.listBranches(filter, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BranchResponseDto> getBranch(@PathVariable UUID id) {
        return ResponseEntity.ok(branchService.getBranch(id));
    }

    @PostMapping
    public ResponseEntity<BranchTokenResponseDto> registerBranch(@Valid @RequestBody CreateBranchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(branchService.registerBranch(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BranchResponseDto> updateBranch(@PathVariable UUID id, @Valid @RequestBody UpdateBranchRequest request) {
        return ResponseEntity.ok(branchService.updateBranch(id, request));
    }

    @PostMapping("/{id}/rotate-token")
    public ResponseEntity<BranchTokenResponseDto> rotateToken(@PathVariable UUID id) {
        return ResponseEntity.ok(branchService.rotateToken(id));
    }
}
