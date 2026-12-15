--liquibase formatted sql
--changeset sapargo:049-vehicle-passenger-limits
ALTER TABLE catalog_items ADD COLUMN max_passengers integer;
UPDATE catalog_items SET max_passengers = CASE code WHEN 'CAR' THEN 3 WHEN 'MINIVAN' THEN 6 ELSE 8 END
    WHERE kind = 'VEHICLE_TYPE' AND 'PASSENGER' = ANY(applies_to);
ALTER TABLE catalog_items ADD CONSTRAINT ck_catalog_items_max_passengers CHECK (
    (kind = 'VEHICLE_TYPE' AND 'PASSENGER' = ANY(applies_to) AND max_passengers BETWEEN 1 AND 8)
    OR (NOT (kind = 'VEHICLE_TYPE' AND 'PASSENGER' = ANY(applies_to)) AND max_passengers IS NULL)
);
