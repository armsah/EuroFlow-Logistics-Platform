CREATE TABLE orders (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    customer_reference VARCHAR(100) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT chk_orders_customer_reference
        CHECK (CHAR_LENGTH(TRIM(customer_reference)) > 0),

    CONSTRAINT chk_orders_status
        CHECK (
            status IN (
                'CREATED',
                'INVENTORY_RESERVED',
                'INVENTORY_REJECTED',
                'SHIPMENT_CREATED',
                'SHIPPED',
                'DELIVERED',
                'CANCELLED'
            )
        )
);

CREATE INDEX idx_orders_tenant_id
    ON orders (tenant_id);

CREATE INDEX idx_orders_tenant_created_at
    ON orders (tenant_id, created_at DESC);