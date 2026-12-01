--liquibase formatted sql
--changeset sapargo:044-catalog-applicability
ALTER TABLE catalog_items ADD COLUMN applies_to varchar(30)[] NOT NULL DEFAULT '{}';
ALTER TABLE catalog_items DROP CONSTRAINT ck_catalog_items_kind;
ALTER TABLE catalog_items ADD CONSTRAINT ck_catalog_items_kind
    CHECK (kind IN ('SERVICE_TYPE', 'SERVICE_CATEGORY', 'VEHICLE_TYPE', 'BODY_TYPE', 'PARCEL_CATEGORY', 'ANIMAL_TYPE'));
UPDATE catalog_items SET applies_to = ARRAY['PASSENGER']::varchar[]
    WHERE kind = 'VEHICLE_TYPE' AND code IN ('CAR', 'MINIVAN');
UPDATE catalog_items SET applies_to = ARRAY['CARGO']::varchar[]
    WHERE kind = 'VEHICLE_TYPE' AND code NOT IN ('CAR', 'MINIVAN');
INSERT INTO catalog_items (kind, code, name_ru, name_ky, system, sort_order, applies_to) VALUES
    ('VEHICLE_TYPE', 'TAXI', 'Такси', 'Такси', true, 22, ARRAY['PASSENGER']::varchar[]),
    ('VEHICLE_TYPE', 'MINIBUS', 'Маршрутка', 'Маршрутка', true, 24, ARRAY['PASSENGER']::varchar[]),
    ('VEHICLE_TYPE', 'BUS', 'Автобус', 'Автобус', true, 26, ARRAY['PASSENGER']::varchar[]),
    ('VEHICLE_TYPE', 'VAN', 'Бус', 'Бус', true, 45, ARRAY['CARGO']::varchar[]),
    ('VEHICLE_TYPE', 'SEMI_TRUCK', 'Фура', 'Фура', true, 60, ARRAY['CARGO']::varchar[]),
    ('VEHICLE_TYPE', 'TOW_TRUCK', 'Эвакуатор', 'Эвакуатор', true, 70, ARRAY['CARGO']::varchar[]),
    ('VEHICLE_TYPE', 'SPECIAL_EQUIPMENT', 'Спецтехника', 'Атайын техника', true, 80, ARRAY['CARGO']::varchar[]),
    ('VEHICLE_TYPE', 'OTHER', 'Другое', 'Башка', true, 90, ARRAY['CARGO']::varchar[]),
    ('SERVICE_CATEGORY', 'MOVING', 'Переезд', 'Көчүү', true, 10, ARRAY['CARGO']::varchar[]),
    ('SERVICE_CATEGORY', 'COMMERCIAL_CARGO', 'Коммерческий груз', 'Коммерциялык жүк', true, 20, ARRAY['CARGO']::varchar[]);
ALTER TABLE catalog_items ADD CONSTRAINT ck_catalog_items_applies_to CHECK (
    (kind = 'VEHICLE_TYPE' AND cardinality(applies_to) > 0
        AND applies_to <@ ARRAY['PASSENGER', 'CARGO']::varchar[])
    OR (kind = 'SERVICE_CATEGORY' AND cardinality(applies_to) > 0
        AND applies_to <@ ARRAY['CARGO', 'ANIMALS']::varchar[])
    OR (kind NOT IN ('VEHICLE_TYPE', 'SERVICE_CATEGORY') AND cardinality(applies_to) = 0)
);

--changeset sapargo:044-vehicle-type-references
ALTER TABLE vehicles DROP CONSTRAINT ck_vehicles_vehicle_type;
ALTER TABLE vehicles
    ADD COLUMN vehicle_type_kind varchar(30) NOT NULL DEFAULT 'VEHICLE_TYPE',
    ADD CONSTRAINT ck_vehicles_vehicle_type_kind CHECK (vehicle_type_kind = 'VEHICLE_TYPE'),
    ADD CONSTRAINT fk_vehicles_vehicle_type FOREIGN KEY (vehicle_type_kind, vehicle_type)
        REFERENCES catalog_items (kind, code);
ALTER TABLE cargo_requests DROP CONSTRAINT ck_cargo_requests_vehicle_type;
ALTER TABLE cargo_requests
    ADD COLUMN vehicle_type_kind varchar(30) NOT NULL DEFAULT 'VEHICLE_TYPE',
    ADD CONSTRAINT ck_cargo_requests_vehicle_type_kind CHECK (vehicle_type_kind = 'VEHICLE_TYPE'),
    ADD CONSTRAINT fk_cargo_requests_vehicle_type FOREIGN KEY (vehicle_type_kind, vehicle_type)
        REFERENCES catalog_items (kind, code);
ALTER TABLE ride_requests
    ADD COLUMN vehicle_type_kind varchar(30) NOT NULL DEFAULT 'VEHICLE_TYPE',
    ADD CONSTRAINT ck_ride_requests_vehicle_type_kind CHECK (vehicle_type_kind = 'VEHICLE_TYPE'),
    ADD CONSTRAINT fk_ride_requests_vehicle_type FOREIGN KEY (vehicle_type_kind, vehicle_type)
        REFERENCES catalog_items (kind, code);
ALTER TABLE parcel_orders
    ADD COLUMN vehicle_type_kind varchar(30) NOT NULL DEFAULT 'VEHICLE_TYPE',
    ADD CONSTRAINT ck_parcel_orders_vehicle_type_kind CHECK (vehicle_type_kind = 'VEHICLE_TYPE'),
    ADD CONSTRAINT fk_parcel_orders_vehicle_type FOREIGN KEY (vehicle_type_kind, vehicle_type)
        REFERENCES catalog_items (kind, code);
ALTER TABLE commission_settings
    ADD COLUMN vehicle_type_kind varchar(30) NOT NULL DEFAULT 'VEHICLE_TYPE',
    ADD CONSTRAINT ck_commission_settings_vehicle_type_kind CHECK (vehicle_type_kind = 'VEHICLE_TYPE'),
    ADD CONSTRAINT fk_commission_settings_vehicle_type FOREIGN KEY (vehicle_type_kind, vehicle_type)
        REFERENCES catalog_items (kind, code);

--changeset sapargo:044-cargo-service-category
ALTER TABLE cargo_requests
    ADD COLUMN service_category varchar(30),
    ADD COLUMN service_category_kind varchar(30) NOT NULL DEFAULT 'SERVICE_CATEGORY',
    ADD CONSTRAINT ck_cargo_requests_service_category_kind CHECK (service_category_kind = 'SERVICE_CATEGORY'),
    ADD CONSTRAINT fk_cargo_requests_service_category FOREIGN KEY (service_category_kind, service_category)
        REFERENCES catalog_items (kind, code);
CREATE INDEX idx_cargo_requests_service_category ON cargo_requests (service_category) WHERE service_category IS NOT NULL;

--changeset sapargo:044-admin-actions-service-category
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_target;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_target CHECK ((target_type = 'RESTRICTION' AND target_kind IS NULL)
    OR (target_type = 'LISTING' AND target_kind IN ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT'))
    OR (target_type = 'ORDER' AND target_kind IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT'))
    OR (target_type = 'CATALOG_ITEM' AND target_kind IN ('SERVICE_TYPE','SERVICE_CATEGORY','VEHICLE_TYPE','BODY_TYPE','PARCEL_CATEGORY','ANIMAL_TYPE'))
    OR (target_type = 'REVIEW' AND target_kind IS NULL) OR (target_type = 'COMPLAINT' AND target_kind = 'COMPLAINT')
    OR (target_type = 'BALANCE_OPERATION' AND target_kind IN ('TOP_UP','ADJUSTMENT','SERVICE_PAYMENT'))
    OR (target_type IN ('PROMOTION','PROMOTION_TARIFF') AND target_kind IN ('BOOST','HIGHLIGHT','URGENT')));
