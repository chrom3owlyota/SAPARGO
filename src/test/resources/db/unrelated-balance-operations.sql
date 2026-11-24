-- Existing operations for another driver must not affect commission assertions.
-- This fixture runs in each test's transaction and is rolled back with that test.
INSERT INTO driver_balances (driver_id, amount)
SELECT id, 0 FROM users WHERE email = 'driver1@demo.test'
ON CONFLICT (driver_id) DO NOTHING;

WITH credited AS (
    UPDATE driver_balances
    SET amount = amount + 50
    WHERE driver_id = (SELECT id FROM users WHERE email = 'driver1@demo.test')
    RETURNING driver_id, amount
)
INSERT INTO balance_operations (driver_id, type, amount, balance_after, reason)
SELECT driver_id, 'TOP_UP', 50, amount, 'Unrelated driver top-up 1' FROM credited;

WITH credited AS (
    UPDATE driver_balances
    SET amount = amount + 75
    WHERE driver_id = (SELECT id FROM users WHERE email = 'driver1@demo.test')
    RETURNING driver_id, amount
)
INSERT INTO balance_operations (driver_id, type, amount, balance_after, reason)
SELECT driver_id, 'TOP_UP', 75, amount, 'Unrelated driver top-up 2' FROM credited;
