ALTER TABLE assignments
    ADD COLUMN start_date DATE;

ALTER TABLE assignments
    ADD CONSTRAINT ck_assignments_start_before_due
    CHECK (start_date IS NULL OR start_date <= (due_at AT TIME ZONE 'Asia/Seoul')::date);
