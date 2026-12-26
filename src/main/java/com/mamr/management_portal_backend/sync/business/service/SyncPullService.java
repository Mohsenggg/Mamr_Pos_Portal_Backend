package com.mamr.management_portal_backend.sync.business.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.mamr.management_portal_backend.branch.business.security.BranchPrincipal;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.common.business.exception.BadRequestException;
import com.mamr.management_portal_backend.sync.business.event.ChangeLogRecorder;
import com.mamr.management_portal_backend.sync.persistence.model.CentralChangeLog;
import com.mamr.management_portal_backend.sync.persistence.repository.CentralChangeLogRepository;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncChangeDto;
import com.mamr.management_portal_backend.sync.presentation.dto.response.SyncPullResponseDto;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class SyncPullService {

    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 500;

    private final CentralChangeLogRepository centralChangeLogRepository;
    private final BranchRepository branchRepository;
    private final EntityManager entityManager;
    private final TransactionTemplate readOnlyPullTx;
    private final TransactionTemplate telemetryWriteTx;

    public SyncPullService(CentralChangeLogRepository centralChangeLogRepository,
                           BranchRepository branchRepository,
                           EntityManager entityManager,
                           PlatformTransactionManager transactionManager) {
        this.centralChangeLogRepository = centralChangeLogRepository;
        this.branchRepository = branchRepository;
        this.entityManager = entityManager;

        this.readOnlyPullTx = new TransactionTemplate(transactionManager);
        this.readOnlyPullTx.setReadOnly(true);

        this.telemetryWriteTx = new TransactionTemplate(transactionManager);
        this.telemetryWriteTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // Downstream pull with short shared-locked read transaction followed by separate telemetry update transaction

    public SyncPullResponseDto pull(BranchPrincipal principal, long sinceVersion, int limit) {
        if (sinceVersion < 0) {
            throw new BadRequestException("sinceVersion must be greater than or equal to 0");
        }
        if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
            throw new BadRequestException("limit must be between " + MIN_LIMIT + " and " + MAX_LIMIT);
        }

        PullChunk chunk = readOnlyPullTx.execute(status -> {
            // Wait for any in-flight central_change_log writers to commit while allowing concurrent pulls in parallel
            entityManager.createNativeQuery("SELECT pg_advisory_xact_lock_shared(:lockId)")
                    .setParameter("lockId", ChangeLogRecorder.SYNC_LOG_ADVISORY_LOCK_ID)
                    .getSingleResult();

            List<CentralChangeLog> rows = centralChangeLogRepository.findChangesForBranch(
                    sinceVersion, principal.getBranchId(), PageRequest.of(0, limit + 1)
            );

            boolean hasMore = rows.size() > limit;
            List<CentralChangeLog> pageRows = hasMore ? rows.subList(0, limit) : rows;
            long nextCursor = pageRows.isEmpty() ? sinceVersion : pageRows.get(pageRows.size() - 1).getSyncVersion();

            List<SyncChangeDto> changes = pageRows.stream()
                    .map(this::toChangeDto)
                    .toList();

            return new PullChunk(changes, nextCursor, hasMore);
        });

        Instant now = Instant.now();
        telemetryWriteTx.executeWithoutResult(status ->
                branchRepository.updateSyncTelemetry(principal.getBranchId(), sinceVersion, principal.getAppVersion(), now)
        );

        if (!chunk.changes().isEmpty()) {
            log.info("Sync pull served branch={} sinceVersion={} returned={} nextCursor={} hasMore={}",
                    principal.getBranchCode(), sinceVersion, chunk.changes().size(), chunk.nextCursor(), chunk.hasMore());
        } else {
            log.debug("Sync pull up-to-date branch={} sinceVersion={}", principal.getBranchCode(), sinceVersion);
        }

        return SyncPullResponseDto.builder()
                .changes(chunk.changes())
                .nextCursor(chunk.nextCursor())
                .hasMore(chunk.hasMore())
                .serverTimeUtc(now)
                .build();
    }

    private SyncChangeDto toChangeDto(CentralChangeLog row) {
        return SyncChangeDto.builder()
                .syncVersion(row.getSyncVersion())
                .entityType(row.getEntityType())
                .entityId(row.getEntityId())
                .operation(row.getOperation())
                .targetBranchId(row.getTargetBranchId())
                .originBranchId(extractOriginBranchId(row.getPayload()))
                .createdAtUtc(row.getCreatedAt())
                .payload(row.getPayload())
                .build();
    }

    private UUID extractOriginBranchId(JsonNode payload) {
        if (payload == null || !payload.hasNonNull("originBranchId")) {
            return null;
        }
        String raw = payload.get("originBranchId").asText();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private record PullChunk(List<SyncChangeDto> changes, long nextCursor, boolean hasMore) {
    }
}
