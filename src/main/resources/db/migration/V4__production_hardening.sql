-- Index central_change_log.created_at to support time-based archival/pruning without full table scans
CREATE INDEX idx_central_change_log_created_at ON central_change_log (created_at);
