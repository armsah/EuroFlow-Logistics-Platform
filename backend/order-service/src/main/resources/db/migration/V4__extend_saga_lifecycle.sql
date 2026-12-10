ALTER TABLE order_sagas
    ADD COLUMN shipment_version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN shipment_status VARCHAR(32),
    ADD COLUMN compensation_state VARCHAR(20)
        NOT NULL DEFAULT 'NONE';

ALTER TABLE order_sagas
    ADD CONSTRAINT chk_saga_shipment_version
        CHECK (shipment_version >= 0),
    ADD CONSTRAINT chk_saga_compensation_state
        CHECK (
            compensation_state IN (
                'NONE',
                'REQUESTED',
                'COMPLETED'
            )
        );