-- =====================================================================
-- V5: vector_sync_jobs (docs/06 §3.11)
-- =====================================================================

CREATE TABLE vector_sync_jobs (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    target_type   varchar(20) NOT NULL CHECK (target_type IN ('BOOK', 'DOCUMENT')),
    target_id     uuid NOT NULL,
    operation     varchar(20) NOT NULL CHECK (operation IN ('UPSERT', 'DELETE', 'REBUILD')),
    status        job_status NOT NULL DEFAULT 'PENDING',
    attempts      int NOT NULL DEFAULT 0,
    max_attempts  int NOT NULL DEFAULT 5,
    error         text,
    next_retry_at timestamptz NOT NULL DEFAULT now(),
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vector_sync_jobs_pending
    ON vector_sync_jobs (status, next_retry_at)
    WHERE status = 'PENDING';