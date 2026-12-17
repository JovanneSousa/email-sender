-- Migration idempotente para bancos já inicializados com baseline-version=1 (ex.: hml no Neon)
-- onde a V1 foi ignorada pelo baseline padrão do Flyway. Em bancos novos (prd), não altera nada.

CREATE TABLE IF NOT EXISTS tb_email_messages (
    id                  UUID PRIMARY KEY,
    event_id            VARCHAR(100) NOT NULL,
    schema_version      VARCHAR(20)  NOT NULL,
    source_service      VARCHAR(100) NOT NULL,
    to_email            VARCHAR(320) NOT NULL,
    subject             VARCHAR(500) NOT NULL,
    html_body           TEXT,
    text_body           TEXT,
    from_name           VARCHAR(200),
    reply_to            VARCHAR(320),
    sensitive           BOOLEAN      NOT NULL DEFAULT FALSE,
    provider            VARCHAR(50)  NOT NULL,
    provider_message_id VARCHAR(150),
    current_status      VARCHAR(30)  NOT NULL,
    attempt_count       INTEGER      NOT NULL DEFAULT 0,
    last_error          TEXT,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_email_messages_event_id UNIQUE (event_id)
);

CREATE INDEX IF NOT EXISTS idx_email_messages_status_created
    ON tb_email_messages (current_status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_email_messages_source_created
    ON tb_email_messages (source_service, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_email_messages_to_email
    ON tb_email_messages (to_email);

CREATE INDEX IF NOT EXISTS idx_email_messages_provider_msg_id
    ON tb_email_messages (provider_message_id)
    WHERE provider_message_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS tb_email_events (
    id                  UUID PRIMARY KEY,
    email_message_id    UUID         NOT NULL REFERENCES tb_email_messages(id) ON DELETE CASCADE,
    event_type          VARCHAR(40)  NOT NULL,
    attempt             INTEGER,
    error_message       TEXT,
    provider_event_id   VARCHAR(150),
    raw_payload         TEXT,
    occurred_at         TIMESTAMPTZ  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_email_events_message_occurred
    ON tb_email_events (email_message_id, occurred_at ASC);

CREATE UNIQUE INDEX IF NOT EXISTS uk_email_events_provider_event_id
    ON tb_email_events (provider_event_id)
    WHERE provider_event_id IS NOT NULL;
