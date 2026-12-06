WITH invalid AS (
    SELECT v.id, row_number() OVER (ORDER BY u.email, v.id) AS position
    FROM vehicles v
    JOIN users u ON u.id = v.owner_id
    WHERE lower(u.email) LIKE '%@demo.test'
      AND v.license_plate !~ '^(0[1-9]|1[01])[0-9]{3}[A-Z]{2,3}$'
      AND v.license_plate !~ '^[ABCDEFHINOSTZ][0-9]{4}[A-Z]{2}$'
), free AS (
    SELECT plate, row_number() OVER (ORDER BY priority) AS position
    FROM (VALUES (1, '01111SGC'), (2, '01222SGD'), (3, '01333SGE'), (4, '01444SGF'), (5, '01555SGH'),
                 (6, '01666SGK'), (7, '01999SGM'), (8, '01123SGN'), (9, '01234SGP'), (10, '01345SGR'))
         AS candidates(priority, plate)
    WHERE NOT EXISTS (SELECT 1 FROM vehicles taken WHERE taken.license_plate = candidates.plate)
)
UPDATE vehicles
SET license_plate = free.plate
FROM invalid
JOIN free ON free.position = invalid.position
WHERE vehicles.id = invalid.id;
