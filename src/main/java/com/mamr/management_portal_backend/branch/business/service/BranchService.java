package com.mamr.management_portal_backend.branch.business.service;

import com.mamr.management_portal_backend.branch.business.security.BranchTokenHasher;
import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchSpecification;
import com.mamr.management_portal_backend.branch.presentation.dto.request.BranchSearchFilter;
import com.mamr.management_portal_backend.branch.presentation.dto.request.CreateBranchRequest;
import com.mamr.management_portal_backend.branch.presentation.dto.request.UpdateBranchRequest;
import com.mamr.management_portal_backend.branch.presentation.dto.response.BranchResponseDto;
import com.mamr.management_portal_backend.branch.presentation.dto.response.BranchTokenResponseDto;
import com.mamr.management_portal_backend.common.business.exception.ConflictException;
import com.mamr.management_portal_backend.common.business.exception.ResourceNotFoundException;
import com.mamr.management_portal_backend.common.business.util.PaginationUtils;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BranchService {

    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "updatedAt", "code", "name", "status", "lastSyncAt", "lastPulledVersion");

    private final BranchRepository branchRepository;
    private final BranchTokenHasher branchTokenHasher;

    // Branch read operations

    @Transactional(readOnly = true)
    public PageResponseDto<BranchResponseDto> listBranches(BranchSearchFilter filter, Pageable pageable) {
        Pageable normalized = PaginationUtils.normalize(pageable, DEFAULT_PAGE_SIZE, DEFAULT_SORT, ALLOWED_SORT_FIELDS);
        Page<Branch> page = branchRepository.findAll(BranchSpecification.withFilters(filter), normalized);
        return PageResponseDto.from(page, this::toResponseDto);
    }

    @Transactional(readOnly = true)
    public BranchResponseDto getBranch(UUID id) {
        Branch branch = branchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found: " + id));
        return toResponseDto(branch);
    }

    // Branch write & token management operations

    @Transactional
    public BranchTokenResponseDto registerBranch(CreateBranchRequest request) {
        String normalizedCode = request.getCode().trim().toUpperCase();
        if (branchRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ConflictException("Branch code already exists: " + normalizedCode);
        }

        UUID branchId = request.getId() != null ? request.getId() : UuidV7Generator.next();
        if (request.getId() != null && branchRepository.existsById(branchId)) {
            throw new ConflictException("Branch already exists with id: " + branchId);
        }

        String rawToken = branchTokenHasher.generateRawToken();
        String tokenHash = branchTokenHasher.hashToken(rawToken);
        Instant now = Instant.now();

        Branch branch = Branch.builder()
                .id(branchId)
                .code(normalizedCode)
                .name(request.getName().trim())
                .address(normalizeNullable(request.getAddress()))
                .phone(normalizeNullable(request.getPhone()))
                .apiTokenHash(tokenHash)
                .status(BranchStatus.ACTIVE)
                .lastPulledVersion(0L)
                .build();
        branch.setCreatedAt(now);
        branch.setUpdatedAt(now);

        Branch saved = branchRepository.saveAndFlush(branch);
        return toTokenResponseDto(saved, rawToken);
    }

    @Transactional
    public BranchResponseDto updateBranch(UUID id, UpdateBranchRequest request) {
        Branch branch = branchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found: " + id));

        branch.setName(request.getName().trim());
        branch.setAddress(normalizeNullable(request.getAddress()));
        branch.setPhone(normalizeNullable(request.getPhone()));
        if (request.getStatus() != null) {
            branch.setStatus(request.getStatus());
        }
        branch.setUpdatedAt(Instant.now());

        Branch saved = branchRepository.saveAndFlush(branch);
        return toResponseDto(saved);
    }

    @Transactional
    public BranchTokenResponseDto rotateToken(UUID id) {
        Branch branch = branchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found: " + id));

        String rawToken = branchTokenHasher.generateRawToken();
        branch.setApiTokenHash(branchTokenHasher.hashToken(rawToken));
        branch.setUpdatedAt(Instant.now());

        Branch saved = branchRepository.saveAndFlush(branch);
        return toTokenResponseDto(saved, rawToken);
    }

    // Mapping helpers

    private BranchResponseDto toResponseDto(Branch branch) {
        return BranchResponseDto.builder()
                .id(branch.getId())
                .code(branch.getCode())
                .name(branch.getName())
                .address(branch.getAddress())
                .phone(branch.getPhone())
                .status(branch.getStatus())
                .lastSyncAt(branch.getLastSyncAt())
                .lastPulledVersion(branch.getLastPulledVersion())
                .appVersion(branch.getAppVersion())
                .createdAt(branch.getCreatedAt())
                .updatedAt(branch.getUpdatedAt())
                .build();
    }

    private BranchTokenResponseDto toTokenResponseDto(Branch branch, String rawToken) {
        return BranchTokenResponseDto.builder()
                .id(branch.getId())
                .code(branch.getCode())
                .name(branch.getName())
                .address(branch.getAddress())
                .phone(branch.getPhone())
                .status(branch.getStatus())
                .lastSyncAt(branch.getLastSyncAt())
                .lastPulledVersion(branch.getLastPulledVersion())
                .appVersion(branch.getAppVersion())
                .createdAt(branch.getCreatedAt())
                .updatedAt(branch.getUpdatedAt())
                .apiToken(rawToken)
                .build();
    }

    private String normalizeNullable(String value) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : null;
    }
}
