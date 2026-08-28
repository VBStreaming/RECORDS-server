ALTER TABLE notification_push_tokens RENAME TO notification_fcm_tokens;

CREATE TABLE notification_push_subscriptions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    endpoint VARCHAR(2048) NOT NULL,
    p256dh VARCHAR(256) NOT NULL,
    auth VARCHAR(256) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_notification_push_subscriptions_endpoint UNIQUE (endpoint)
);

CREATE INDEX ix_notification_push_subscriptions_user ON notification_push_subscriptions(user_id);
