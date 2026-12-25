CREATE TABLE sync_conflicts (
    id            UUID PRIMARY KEY,
    event_id      UUID NOT NULL REFERENCES sync_inbox (event_id),
    branch_id     UUID NOT NULL REFERENCES branches (id),
    entity_type   VARCHAR(50) NOT NULL,
    entity_id     UUID NOT NULL,
    conflict_type VARCHAR(40) NOT NULL,
    conflict_key  VARCHAR(255),
    payload       JSONB NOT NULL,
    status        VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at   TIMESTAMPTZ,
    CONSTRAINT uk_sync_conflicts_event_id UNIQUE (event_id)
);

CREATE INDEX idx_sync_conflicts_status_created ON sync_conflicts (status, created_at DESC);
CREATE INDEX idx_sync_conflicts_branch_status ON sync_conflicts (branch_id, status);
