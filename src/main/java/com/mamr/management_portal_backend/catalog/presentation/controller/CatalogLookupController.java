package com.mamr.management_portal_backend.catalog.presentation.controller;

import com.mamr.management_portal_backend.catalog.business.service.CatalogLookupService;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.CreateReferenceDataRequest;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ReferenceItemDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/catalog/lookups")
@RequiredArgsConstructor
public class CatalogLookupController {

    private final CatalogLookupService catalogLookupService;

    // Categories

    @GetMapping("/categories")
    public ResponseEntity<List<ReferenceItemDto>> getCategories() {
        return ResponseEntity.ok(catalogLookupService.getCategories());
    }

    @PostMapping("/categories")
    public ResponseEntity<ReferenceItemDto> createCategory(@Valid @RequestBody CreateReferenceDataRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogLookupService.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    public ResponseEntity<ReferenceItemDto> updateCategory(@PathVariable UUID id, @Valid @RequestBody CreateReferenceDataRequest request) {
        return ResponseEntity.ok(catalogLookupService.updateCategory(id, request));
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID id) {
        catalogLookupService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    // Manufacturers

    @GetMapping("/manufacturers")
    public ResponseEntity<List<ReferenceItemDto>> getManufacturers() {
        return ResponseEntity.ok(catalogLookupService.getManufacturers());
    }

    @PostMapping("/manufacturers")
    public ResponseEntity<ReferenceItemDto> createManufacturer(@Valid @RequestBody CreateReferenceDataRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogLookupService.createManufacturer(request));
    }

    @PutMapping("/manufacturers/{id}")
    public ResponseEntity<ReferenceItemDto> updateManufacturer(@PathVariable UUID id, @Valid @RequestBody CreateReferenceDataRequest request) {
        return ResponseEntity.ok(catalogLookupService.updateManufacturer(id, request));
    }

    @DeleteMapping("/manufacturers/{id}")
    public ResponseEntity<Void> deleteManufacturer(@PathVariable UUID id) {
        catalogLookupService.deleteManufacturer(id);
        return ResponseEntity.noContent().build();
    }

    // Suppliers

    @GetMapping("/suppliers")
    public ResponseEntity<List<ReferenceItemDto>> getSuppliers() {
        return ResponseEntity.ok(catalogLookupService.getSuppliers());
    }

    @PostMapping("/suppliers")
    public ResponseEntity<ReferenceItemDto> createSupplier(@Valid @RequestBody CreateReferenceDataRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogLookupService.createSupplier(request));
    }

    @PutMapping("/suppliers/{id}")
    public ResponseEntity<ReferenceItemDto> updateSupplier(@PathVariable UUID id, @Valid @RequestBody CreateReferenceDataRequest request) {
        return ResponseEntity.ok(catalogLookupService.updateSupplier(id, request));
    }

    @DeleteMapping("/suppliers/{id}")
    public ResponseEntity<Void> deleteSupplier(@PathVariable UUID id) {
        catalogLookupService.deleteSupplier(id);
        return ResponseEntity.noContent().build();
    }
}
