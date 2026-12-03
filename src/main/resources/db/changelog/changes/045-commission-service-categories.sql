--liquibase formatted sql
--changeset sapargo:045-commission-service-categories
ALTER TABLE commission_settings
    ADD COLUMN service_category varchar(30),
    ADD COLUMN service_category_kind varchar(30) NOT NULL DEFAULT 'SERVICE_CATEGORY',
    ADD CONSTRAINT ck_commission_settings_service_category_kind CHECK (service_category_kind = 'SERVICE_CATEGORY'),
    ADD CONSTRAINT fk_commission_settings_service_category FOREIGN KEY (service_category_kind, service_category)
        REFERENCES catalog_items (kind, code);
ALTER TABLE commission_settings DROP CONSTRAINT ck_commission_scope;
ALTER TABLE commission_settings ADD CONSTRAINT ck_commission_scope CHECK (
    (scope = 'GENERAL' AND service_type IS NULL AND service_category IS NULL AND vehicle_type IS NULL) OR
    (scope = 'SERVICE' AND vehicle_type IS NULL
        AND ((service_type IS NOT NULL AND service_category IS NULL)
            OR (service_type IS NULL AND service_category IS NOT NULL))) OR
    (scope = 'VEHICLE' AND service_type IS NULL AND service_category IS NULL AND vehicle_type IS NOT NULL)
);
CREATE UNIQUE INDEX uq_commission_service_category ON commission_settings (service_category)
    WHERE scope = 'SERVICE' AND service_category IS NOT NULL;
