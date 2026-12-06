WITH invalid AS (
    SELECT v.id, row_number() OVER (ORDER BY v.created_at, v.id) AS position
    FROM vehicles v
    WHERE v.license_plate !~ '^(0[1-9]|1[01])[0-9]{3}[A-Z]{2,3}$'
      AND v.license_plate !~ '^[ABCDEFHINOSTZ][0-9]{4}[A-Z]{2}$'
), free AS (
    SELECT plate, row_number() OVER (ORDER BY number) AS position
    FROM (SELECT number, '02' || lpad(number::text, 3, '0') || 'TST' AS plate
          FROM generate_series(1, 999) AS number) AS candidates
    WHERE NOT EXISTS (SELECT 1 FROM vehicles taken WHERE taken.license_plate = candidates.plate)
)
UPDATE vehicles
SET license_plate = free.plate
FROM invalid
JOIN free ON free.position = invalid.position
WHERE vehicles.id = invalid.id;
