CREATE TABLE inventory_items
(
    id UUID PRIMARY KEY,

    tenant_id UUID NOT NULL,

    sku VARCHAR(100) NOT NULL,

    total_quantity INTEGER NOT NULL,

    reserved_quantity INTEGER NOT NULL DEFAULT 0,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_inventory_tenant_sku
        UNIQUE (tenant_id, sku),

    CONSTRAINT chk_inventory_sku
        CHECK (length(trim(sku)) > 0),

    CONSTRAINT chk_inventory_total_quantity
        CHECK (total_quantity >= 0),

    CONSTRAINT chk_inventory_reserved_quantity
        CHECK (
            reserved_quantity >= 0
            AND reserved_quantity <= total_quantity
        ),

    CONSTRAINT chk_inventory_version
        CHECK (version >= 0)
);

CREATE INDEX idx_inventory_tenant_created_at
    ON inventory_items (tenant_id, created_at DESC);