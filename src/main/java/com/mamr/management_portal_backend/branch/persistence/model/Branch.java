package com.mamr.management_portal_backend.branch.persistence.model;

import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.common.persistence.model.BaseAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "branches")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Branch extends BaseAuditable {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "phone", length = 50)
    private String phone;

    @Column(name = "api_token_hash", nullable = false, length = 255)
    private String apiTokenHash;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BranchStatus status = BranchStatus.ACTIVE;

    @Column(name = "last_sync_at")
    private Instant lastSyncAt;

    @Builder.Default
    @Column(name = "last_pulled_version", nullable = false)
    private long lastPulledVersion = 0L;

    @Column(name = "app_version", length = 50)
    private String appVersion;

    @Override
    protected void onCreate() {
        if (this.id == null) {
            this.id = UuidV7Generator.next();
        }
        if (this.status == null) {
            this.status = BranchStatus.ACTIVE;
        }
        super.onCreate();
    }
}
