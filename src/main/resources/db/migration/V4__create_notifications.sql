CREATE TABLE notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    before_deadline_minutes INTEGER NOT NULL DEFAULT 60,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_notification_preferences_before_deadline
        CHECK (before_deadline_minutes IN (10, 30, 60))
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    assignment_id UUID NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL,
    offset_minutes INTEGER NOT NULL,
    title VARCHAR(100) NOT NULL,
    message VARCHAR(255) NOT NULL,
    due_at TIMESTAMPTZ NOT NULL,
    scheduled_at TIMESTAMPTZ NOT NULL,
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_notifications_schedule UNIQUE (assignment_id, type, offset_minutes, due_at)
);

CREATE INDEX ix_notifications_delivery ON notifications(delivered_at, scheduled_at);
CREATE INDEX ix_notifications_user_read ON notifications(user_id, delivered_at, read_at, created_at);
