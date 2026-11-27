--liquibase formatted sql
--changeset sapargo:040-delivery-recipient-consistency

ALTER TABLE cargo_requests ADD CONSTRAINT ck_recipient_type_required CHECK (
    recipient_type IS NOT NULL OR
    (recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
);

ALTER TABLE parcel_orders ADD CONSTRAINT ck_recipient_type_required CHECK (
    recipient_type IS NOT NULL OR
    (recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
);

ALTER TABLE parcel_requests ADD CONSTRAINT ck_recipient_type_required CHECK (
    recipient_type IS NOT NULL OR
    (recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
);

ALTER TABLE free_transport_requests ADD CONSTRAINT ck_recipient_type_required CHECK (
    recipient_type IS NOT NULL OR
    (recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
);

--rollback ALTER TABLE free_transport_requests DROP CONSTRAINT ck_recipient_type_required;
--rollback ALTER TABLE parcel_requests DROP CONSTRAINT ck_recipient_type_required;
--rollback ALTER TABLE parcel_orders DROP CONSTRAINT ck_recipient_type_required;
--rollback ALTER TABLE cargo_requests DROP CONSTRAINT ck_recipient_type_required;
