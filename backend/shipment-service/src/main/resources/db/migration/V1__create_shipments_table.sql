CREATE TABLE shipments (

    id UUID PRIMARY KEY,

    tenant_id UUID NOT NULL,

    order_id UUID NOT NULL,

    tracking_number VARCHAR(100) NOT NULL,

    status VARCHAR(32) NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_shipment_tenant_order
        UNIQUE (tenant_id, order_id),

    CONSTRAINT uq_shipment_tenant_tracking
        UNIQUE (tenant_id, tracking_number),

    CONSTRAINT chk_shipment_tracking_number
        CHECK (LENGTH(TRIM(tracking_number)) > 0),

    CONSTRAINT chk_shipment_version
        CHECK (version >= 0),

    CONSTRAINT chk_shipment_status
        CHECK (
            status IN (
                'CREATED',
                'READY_FOR_DISPATCH',
                'IN_TRANSIT',
                'OUT_FOR_DELIVERY',
                'DELIVERED',
                'DELIVERY_FAILED',
                'CANCELLED'
            )
        )
);

CREATE INDEX idx_shipment_tenant_created_at
    ON shipments (tenant_id, created_at DESC);

CREATE INDEX idx_shipment_tenant_status
    ON shipments (tenant_id, status);