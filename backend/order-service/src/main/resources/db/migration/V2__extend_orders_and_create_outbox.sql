ALTER TABLE orders
    ADD COLUMN sku VARCHAR(100),
    ADD COLUMN quantity INTEGER;

ALTER TABLE orders
    ADD CONSTRAINT chk_order_product_details
    CHECK (
        (sku IS NULL AND quantity IS NULL)
        OR
        (
            sku IS NOT NULL
            AND LENGTH(TRIM(sku)) > 0
            AND quantity IS NOT NULL
            AND quantity > 0
        )
    );

CREATE TABLE outbox_events (
    event_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    topic VARCHAR(200) NOT NULL,
    partition_key VARCHAR(200) NOT NULL,
    payload TEXT NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    attempts INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ,
    last_error VARCHAR(500),

    CONSTRAINT chk_outbox_status
        CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),

    CONSTRAINT chk_outbox_attempts
        CHECK (attempts >= 0),

    CONSTRAINT chk_outbox_published_at
        CHECK (
            (status = 'PUBLISHED' AND published_at IS NOT NULL)
            OR
            (status <> 'PUBLISHED' AND published_at IS NULL)
        )
);

CREATE INDEX idx_outbox_pending
    ON outbox_events (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_outbox_aggregate
    ON outbox_events (tenant_id, aggregate_id);

CREATE INDEX idx_outbox_failed
    ON outbox_events (created_at)
    WHERE status = 'FAILED';