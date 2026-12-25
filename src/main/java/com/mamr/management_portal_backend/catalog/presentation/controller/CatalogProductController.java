package com.mamr.management_portal_backend.catalog.presentation.controller;

import com.mamr.management_portal_backend.catalog.business.service.CatalogProductService;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductManageSaveRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductSearchFilter;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductIdResponse;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductListItemDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductManageDetailDto;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/catalog/products")
@RequiredArgsConstructor
public class CatalogProductController {

    private final CatalogProductService catalogProductService;

    @GetMapping
    public ResponseEntity<PageResponseDto<ProductListItemDto>> listProducts(
            @Valid @ModelAttribute ProductSearchFilter filter,
            @PageableDefault(page = 0, size = 100, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(catalogProductService.listProducts(filter, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductManageDetailDto> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogProductService.getById(id));
    }

    @PostMapping
    public ResponseEntity<ProductIdResponse> createProduct(@Valid @RequestBody ProductManageSaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogProductService.createProduct(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductIdResponse> updateProduct(
            @PathVariable UUID id,
            @RequestParam(required = false, defaultValue = "false") boolean propagateGroupSellingPrice,
            @Valid @RequestBody ProductManageSaveRequest request
    ) {
        boolean shouldPropagate = propagateGroupSellingPrice || Boolean.TRUE.equals(request.getPropagateGroupSellingPrice());
        return ResponseEntity.ok(catalogProductService.updateProduct(id, request, shouldPropagate));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable UUID id) {
        catalogProductService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }
}
