CREATE TABLE deferred_saga_events (

    event_id UUID PRIMARY KEY,

    tenant_id UUID NOT NULL,

    aggregate_id UUID NOT NULL,

    event_type VARCHAR(100) NOT NULL,

    payload TEXT NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    attempts INTEGER NOT NULL DEFAULT 0,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    processed_at TIMESTAMPTZ,

    last_error VARCHAR(500),

    CONSTRAINT chk_deferred_event_status
        CHECK (
            status IN (
                'PENDING',
                'PROCESSED',
                'FAILED'
            )
        ),

    CONSTRAINT chk_deferred_event_attempts
        CHECK (attempts >= 0),

    CONSTRAINT chk_deferred_event_processed_at
        CHECK (
            (status = 'PROCESSED'
                AND processed_at IS NOT NULL)
            OR
            (status <> 'PROCESSED'
                AND processed_at IS NULL)
        )
);

CREATE INDEX idx_deferred_events_pending
    ON deferred_saga_events (
        next_attempt_at,
        created_at
    )
    WHERE status = 'PENDING';

CREATE INDEX idx_deferred_events_aggregate
    ON deferred_saga_events (
        tenant_id,
        aggregate_id
    );

CREATE INDEX idx_deferred_events_failed
    ON deferred_saga_events (created_at)
    WHERE status = 'FAILED';