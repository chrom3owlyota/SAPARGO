--liquibase formatted sql
--changeset yaguzov:030-animal-recipient
ALTER TABLE cargo_requests
    ADD COLUMN recipient_type VARCHAR(16),
    ADD COLUMN recipient_name VARCHAR(100),
    ADD COLUMN recipient_phone VARCHAR(20),
    ADD COLUMN handover_comment VARCHAR(1000),
    ADD CONSTRAINT ck_animal_recipient CHECK (
        (recipient_type IS NULL AND recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
        OR (request_type = 'ANIMALS' AND recipient_type IS NOT NULL AND recipient_type IN ('SENDER', 'OTHER')
            AND recipient_name IS NOT NULL AND length(trim(recipient_name)) > 0
            AND recipient_phone IS NOT NULL AND length(trim(recipient_phone)) > 0)
    );
--rollback ALTER TABLE cargo_requests DROP CONSTRAINT ck_animal_recipient, DROP COLUMN handover_comment, DROP COLUMN recipient_phone, DROP COLUMN recipient_name, DROP COLUMN recipient_type;
