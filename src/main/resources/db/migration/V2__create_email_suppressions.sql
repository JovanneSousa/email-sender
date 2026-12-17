CREATE TABLE IF NOT EXISTS tb_email_suppressions (
    id              UUID PRIMARY KEY,
    email           VARCHAR(320) NOT NULL,
    reason          VARCHAR(40)  NOT NULL,
    details         TEXT,
    source_event_id VARCHAR(150),
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_email_suppressions_email UNIQUE (email)
);

CREATE INDEX IF NOT EXISTS idx_email_suppressions_created_at
    ON tb_email_suppressions (created_at DESC);
