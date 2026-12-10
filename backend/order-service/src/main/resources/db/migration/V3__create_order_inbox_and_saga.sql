CREATE TABLE inbox_events (
    event_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inbox_tenant_aggregate
    ON inbox_events (tenant_id, aggregate_id);

CREATE TABLE order_sagas (
    tenant_id UUID NOT NULL,
    order_id UUID NOT NULL REFERENCES orders(id),
    reservation_id UUID,
    shipment_id UUID,
    inventory_state VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    shipment_state VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (tenant_id, order_id),

    CHECK (inventory_state IN ('PENDING', 'RESERVED', 'REJECTED')),
    CHECK (shipment_state IN ('PENDING', 'CREATED'))
);