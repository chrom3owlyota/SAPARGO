-- Test order SGOQ1A45DSU (9 999 999 999 som, 14.11) inflated admin turnover and commissions.
-- Mark it cancelled; the balance operations stay as they are.
UPDATE passenger_requests
SET status = 'CANCELLED', updated_at = timestamptz '2026-11-14 06:24:00+06'
WHERE id = '349435f2-83b1-4d6f-984a-b88c4c89749c' AND status = 'COMPLETED';

UPDATE status_history
SET changed_at = timestamptz '2026-11-14 06:24:00+06'
WHERE entity_id = '349435f2-83b1-4d6f-984a-b88c4c89749c' AND status = 'CANCELLED'
  AND changed_at > timestamptz '2026-12-01 00:00+06';
