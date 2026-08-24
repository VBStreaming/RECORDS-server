CREATE TABLE assignments (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(100) NOT NULL,
    subject VARCHAR(20) NOT NULL,
    due_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_assignments_title_length CHECK (char_length(btrim(title)) BETWEEN 1 AND 100),
    CONSTRAINT ck_assignments_subject CHECK (subject IN ('KOREAN', 'ENGLISH', 'MATH', 'SOCIAL_STUDIES', 'SCIENCE', 'HISTORY', 'ETC'))
);
CREATE INDEX ix_assignments_user_id_due_at ON assignments(user_id, due_at);
