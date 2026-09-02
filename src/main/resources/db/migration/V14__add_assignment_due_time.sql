ALTER TABLE assignments
    ADD COLUMN due_time TIME;

UPDATE assignments
SET due_time = (due_at AT TIME ZONE 'Asia/Seoul')::time
WHERE due_time IS NULL;
