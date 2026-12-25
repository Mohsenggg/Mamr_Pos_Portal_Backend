package com.mamr.management_portal_backend.catalog.presentation.controller;

import com.mamr.management_portal_backend.catalog.business.service.CatalogTreeService;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.BrandHierarchyRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.BulkGroupPriceUpdateRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.BulkMoveProductsRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.CategoryHierarchyRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.MoveBrandRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.MoveGroupRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.MoveProductRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductGroupHierarchyRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.RenameNodeRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.SetPriceUnificationRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.TreeSearchFilter;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.BrandTreeNodeDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.BulkMoveProductsResponse;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.CategoryChildNodesDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.CategoryTreeNodeDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.GroupPriceSummaryDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductGroupTreeNodeDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductTreeResponseDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductTreeStatisticsDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.TreeProductItemDto;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/catalog/tree")
@RequiredArgsConstructor
public class CatalogTreeController {

    private final CatalogTreeService catalogTreeService;

    // Tree read endpoints

    @GetMapping
    public ResponseEntity<ProductTreeResponseDto> getFullTree(@Valid @ModelAttribute TreeSearchFilter filter) {
        return ResponseEntity.ok(catalogTreeService.getFullTree(filter));
    }

    @GetMapping("/statistics")
    public ResponseEntity<ProductTreeStatisticsDto> getTreeStatistics() {
        return ResponseEntity.ok(catalogTreeService.getTreeStatistics());
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryTreeNodeDto>> getCategorySummaries() {
        return ResponseEntity.ok(catalogTreeService.getCategorySummaries());
    }

    @GetMapping("/categories/{categoryId}/nodes")
    public ResponseEntity<CategoryChildNodesDto> getCategoryChildNodes(@PathVariable UUID categoryId) {
        return ResponseEntity.ok(catalogTreeService.getCategoryChildNodes(categoryId));
    }

    @GetMapping("/brands/{brandId}/groups")
    public ResponseEntity<List<ProductGroupTreeNodeDto>> getBrandGroups(@PathVariable UUID brandId) {
        return ResponseEntity.ok(catalogTreeService.getBrandGroups(brandId));
    }

    @GetMapping("/groups/{groupId}/products")
    public ResponseEntity<PageResponseDto<TreeProductItemDto>> getGroupProducts(
            @PathVariable UUID groupId,
            @PageableDefault(page = 0, size = 100, sort = "name", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(catalogTreeService.getGroupProducts(groupId, pageable));
    }

    // Node creation

    @PostMapping("/categories")
    public ResponseEntity<CategoryTreeNodeDto> createCategory(@Valid @RequestBody CategoryHierarchyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogTreeService.createCategory(request.getName(), request.getCode()));
    }

    @PostMapping("/brands")
    public ResponseEntity<BrandTreeNodeDto> createBrand(@Valid @RequestBody BrandHierarchyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogTreeService.createBrand(request.getName(), request.getCode(), request.getCategoryId()));
    }

    @PostMapping("/groups")
    public ResponseEntity<ProductGroupTreeNodeDto> createProductGroup(@Valid @RequestBody ProductGroupHierarchyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogTreeService.createProductGroup(
                request.getName(), request.getCode(), request.getCategoryId(), request.getBrandId(), request.getIsPriceUnified()
        ));
    }

    // Node deletion (soft-delete empty nodes only)

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID id) {
        catalogTreeService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/brands/{id}")
    public ResponseEntity<Void> deleteBrand(@PathVariable UUID id) {
        catalogTreeService.deleteBrand(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/groups/{id}")
    public ResponseEntity<Void> deleteProductGroup(@PathVariable UUID id) {
        catalogTreeService.deleteProductGroup(id);
        return ResponseEntity.noContent().build();
    }

    // Node renaming

    @PatchMapping("/categories/{id}/rename")
    public ResponseEntity<Map<String, String>> renameCategory(@PathVariable UUID id, @Valid @RequestBody RenameNodeRequest request) {
        catalogTreeService.renameCategory(id, request.getName());
        return ResponseEntity.ok(Map.of("message", "Category renamed successfully"));
    }

    @PatchMapping("/brands/{id}/rename")
    public ResponseEntity<Map<String, String>> renameBrand(@PathVariable UUID id, @Valid @RequestBody RenameNodeRequest request) {
        catalogTreeService.renameBrand(id, request.getName());
        return ResponseEntity.ok(Map.of("message", "Brand renamed successfully"));
    }

    @PatchMapping("/groups/{id}/rename")
    public ResponseEntity<Map<String, String>> renameProductGroup(@PathVariable UUID id, @Valid @RequestBody RenameNodeRequest request) {
        catalogTreeService.renameProductGroup(id, request.getName());
        return ResponseEntity.ok(Map.of("message", "Product group renamed successfully"));
    }

    // Node and product move operations

    @PostMapping("/brands/{id}/move")
    public ResponseEntity<Map<String, String>> moveBrand(@PathVariable UUID id, @Valid @RequestBody MoveBrandRequest request) {
        catalogTreeService.moveBrand(id, request.getTargetCategoryId());
        return ResponseEntity.ok(Map.of("message", "Brand moved successfully"));
    }

    @PostMapping("/groups/{id}/move")
    public ResponseEntity<Map<String, String>> moveProductGroup(@PathVariable UUID id, @Valid @RequestBody MoveGroupRequest request) {
        catalogTreeService.moveProductGroup(id, request.getTargetBrandId());
        return ResponseEntity.ok(Map.of("message", "Product group moved successfully"));
    }

    @PostMapping("/products/{id}/move")
    public ResponseEntity<Map<String, String>> moveProduct(@PathVariable UUID id, @Valid @RequestBody MoveProductRequest request) {
        catalogTreeService.moveProduct(id, request.getTargetGroupId());
        return ResponseEntity.ok(Map.of("message", "Product moved successfully"));
    }

    @PostMapping("/products/bulk-move")
    public ResponseEntity<BulkMoveProductsResponse> bulkMoveProducts(@Valid @RequestBody BulkMoveProductsRequest request) {
        return ResponseEntity.ok(catalogTreeService.bulkMoveProducts(request.getProductIds(), request.getTargetGroupId()));
    }

    // Group price unification operations

    @PatchMapping("/groups/{id}/price-unification")
    public ResponseEntity<Map<String, Object>> setPriceUnification(@PathVariable UUID id, @Valid @RequestBody SetPriceUnificationRequest request) {
        catalogTreeService.setProductGroupPriceUnification(id, request.getIsPriceUnified());
        return ResponseEntity.ok(Map.of(
                "groupId", id,
                "isPriceUnified", request.getIsPriceUnified(),
                "message", "Price unification updated successfully"
        ));
    }

    @GetMapping("/groups/{id}/price-summary")
    public ResponseEntity<GroupPriceSummaryDto> getGroupPriceSummary(@PathVariable UUID id, @RequestParam(required = false) UUID branchId) {
        return ResponseEntity.ok(catalogTreeService.getGroupPriceSummary(id, branchId));
    }

    @PatchMapping("/groups/{id}/selling-price")
    public ResponseEntity<Map<String, String>> updateGroupSellingPrice(@PathVariable UUID id, @Valid @RequestBody BulkGroupPriceUpdateRequest request) {
        catalogTreeService.updateGroupSellingPrice(id, request.getSellingPrice());
        return ResponseEntity.ok(Map.of("message", "Group selling price updated successfully"));
    }
}
