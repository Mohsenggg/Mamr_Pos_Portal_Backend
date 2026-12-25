package com.mamr.management_portal_backend.pricing.presentation.controller;

import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import com.mamr.management_portal_backend.pricing.business.service.PricingMatrixService;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.ApplyAllPricingRequest;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.PricingMatrixFilter;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.UpdateBranchPriceRequest;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.ApplyAllPricingResponse;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.BranchPriceResponseDto;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.GroupedPricingMatrixRowDto;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.PricingMatrixRowDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/pricing")
@RequiredArgsConstructor
public class PricingController {

    private final PricingMatrixService pricingMatrixService;

    @GetMapping("/matrix")
    public ResponseEntity<PageResponseDto<PricingMatrixRowDto>> getPricingMatrix(
            @Valid @ModelAttribute PricingMatrixFilter filter,
            @PageableDefault(page = 0, size = 50, sort = "productName", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(pricingMatrixService.getPricingMatrix(filter, pageable));
    }

    @GetMapping("/matrix/grouped")
    public ResponseEntity<PageResponseDto<GroupedPricingMatrixRowDto>> getGroupedPricingMatrix(
            @Valid @ModelAttribute PricingMatrixFilter filter,
            @PageableDefault(page = 0, size = 50, sort = "productName", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(pricingMatrixService.getGroupedPricingMatrix(filter, pageable));
    }

    @PutMapping("/branches/{branchId}/products/{productId}")
    public ResponseEntity<BranchPriceResponseDto> upsertBranchPrice(
            @PathVariable UUID branchId,
            @PathVariable UUID productId,
            @Valid @RequestBody UpdateBranchPriceRequest request
    ) {
        return ResponseEntity.ok(pricingMatrixService.upsertBranchPrice(branchId, productId, request));
    }

    @DeleteMapping("/branches/{branchId}/products/{productId}")
    public ResponseEntity<Void> resetBranchPrice(
            @PathVariable UUID branchId,
            @PathVariable UUID productId,
            @RequestParam(required = false, defaultValue = "false") boolean propagateGroupSellingPrice
    ) {
        pricingMatrixService.resetBranchPrice(branchId, productId, propagateGroupSellingPrice);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/apply-all")
    public ResponseEntity<ApplyAllPricingResponse> applyAllBranches(@Valid @RequestBody ApplyAllPricingRequest request) {
        return ResponseEntity.ok(pricingMatrixService.applyAllBranches(request));
    }
}
