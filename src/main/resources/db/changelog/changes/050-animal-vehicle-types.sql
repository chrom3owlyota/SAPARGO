--liquibase formatted sql
--changeset sapargo:050-animal-vehicle-types
ALTER TABLE catalog_items DROP CONSTRAINT ck_catalog_items_applies_to;
UPDATE catalog_items SET applies_to = applies_to || ARRAY['ANIMALS']::varchar[]
    WHERE kind = 'VEHICLE_TYPE' AND code IN ('PORTER', 'GAZELLE', 'TRUCK', 'VAN', 'SEMI_TRUCK')
      AND NOT ('ANIMALS' = ANY(applies_to));
ALTER TABLE catalog_items ADD CONSTRAINT ck_catalog_items_applies_to CHECK (
    (kind = 'VEHICLE_TYPE' AND cardinality(applies_to) > 0
        AND applies_to <@ ARRAY['PASSENGER', 'CARGO', 'ANIMALS']::varchar[])
    OR (kind = 'SERVICE_CATEGORY' AND cardinality(applies_to) > 0
        AND applies_to <@ ARRAY['CARGO', 'ANIMALS']::varchar[])
    OR (kind NOT IN ('VEHICLE_TYPE', 'SERVICE_CATEGORY') AND cardinality(applies_to) = 0)
);

--changeset sapargo:050-animal-vehicle-types-cars
UPDATE catalog_items SET applies_to = applies_to || ARRAY['ANIMALS']::varchar[]
    WHERE kind = 'VEHICLE_TYPE' AND code IN ('CAR', 'MINIVAN')
      AND NOT ('ANIMALS' = ANY(applies_to));
