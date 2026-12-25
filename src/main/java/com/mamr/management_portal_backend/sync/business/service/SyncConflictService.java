package com.mamr.management_portal_backend.sync.business.service;

import com.mamr.management_portal_backend.common.business.util.PaginationUtils;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflict;
import com.mamr.management_portal_backend.sync.persistence.repository.SyncConflictRepository;
import com.mamr.management_portal_backend.sync.persistence.repository.SyncConflictSpecification;
import com.mamr.management_portal_backend.sync.presentation.dto.request.SyncConflictSearchFilter;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncConflictDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class SyncConflictService {

    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "resolvedAt", "status", "conflictType", "entityType");

    private final SyncConflictRepository syncConflictRepository;

    // Read-only Phase 1 conflict inspection

    @Transactional(readOnly = true)
    public PageResponseDto<SyncConflictDto> listConflicts(SyncConflictSearchFilter filter, Pageable pageable) {
        Pageable normalized = PaginationUtils.normalize(pageable, DEFAULT_PAGE_SIZE, DEFAULT_SORT, ALLOWED_SORT_FIELDS);
        Page<SyncConflict> page = syncConflictRepository.findAll(SyncConflictSpecification.withFilters(filter), normalized);
        return PageResponseDto.from(page, this::toDto);
    }

    private SyncConflictDto toDto(SyncConflict conflict) {
        return SyncConflictDto.builder()
                .id(conflict.getId())
                .eventId(conflict.getEventId())
                .branchId(conflict.getBranch().getId())
                .branchCode(conflict.getBranch().getCode())
                .entityType(conflict.getEntityType())
                .entityId(conflict.getEntityId())
                .conflictType(conflict.getConflictType())
                .conflictKey(conflict.getConflictKey())
                .payload(conflict.getPayload())
                .status(conflict.getStatus())
                .createdAt(conflict.getCreatedAt())
                .resolvedAt(conflict.getResolvedAt())
                .build();
    }
}
