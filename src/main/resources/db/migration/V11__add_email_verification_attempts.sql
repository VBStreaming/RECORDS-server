ALTER TABLE auth_email_tokens
    ADD COLUMN failed_attempts INTEGER NOT NULL DEFAULT 0;
