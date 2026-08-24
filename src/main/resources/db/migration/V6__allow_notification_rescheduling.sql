ALTER TABLE notifications DROP CONSTRAINT uq_notifications_schedule;

CREATE UNIQUE INDEX uq_notifications_pending_schedule
    ON notifications (assignment_id, type, offset_minutes, due_at)
    WHERE delivered_at IS NULL;
