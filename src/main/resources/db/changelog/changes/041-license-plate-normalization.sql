--liquibase formatted sql
--changeset sapargo:041-license-plate-normalization

UPDATE vehicles
SET license_plate = translate(
        regexp_replace(upper(license_plate), '[[:space:].-]', '', 'g'),
        'АВЕКМНОРСТУХ',
        'ABEKMHOPCTYX')
WHERE license_plate IS DISTINCT FROM translate(
        regexp_replace(upper(license_plate), '[[:space:].-]', '', 'g'),
        'АВЕКМНОРСТУХ',
        'ABEKMHOPCTYX');

--changeset sapargo:041-license-plate-unique
--preconditions onFail:CONTINUE
--precondition-sql-check expectedResult:0 SELECT count(*) FROM (SELECT license_plate FROM vehicles GROUP BY license_plate HAVING count(*) > 1) duplicates
CREATE UNIQUE INDEX uq_vehicles_license_plate ON vehicles (license_plate);
