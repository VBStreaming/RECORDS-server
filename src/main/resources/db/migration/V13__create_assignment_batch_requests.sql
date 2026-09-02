CREATE TABLE assignment_batch_requests (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    idempotency_key VARCHAR(128) NOT NULL,
    extraction_batch_id VARCHAR(100) NOT NULL,
    assignment_ids TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_assignment_batch_requests_user_key UNIQUE (user_id, idempotency_key)
);

CREATE INDEX ix_assignment_batch_requests_created_at ON assignment_batch_requests(created_at);
