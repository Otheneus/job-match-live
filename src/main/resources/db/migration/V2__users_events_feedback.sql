-- Multi-user version: accounts, per-user data, product events and feedback.

CREATE TABLE app_user (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    last_seen_at  TIMESTAMPTZ
);

-- Rows from the single-user version have no owner, so they cannot be kept.
DELETE FROM job_application;
DELETE FROM analysis;

ALTER TABLE analysis ADD COLUMN user_id BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE;
CREATE INDEX idx_analysis_user ON analysis (user_id, created_at DESC);

ALTER TABLE job_application ADD COLUMN user_id BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE;
CREATE INDEX idx_application_user ON job_application (user_id, updated_at DESC);

-- Product analytics: one row per thing that happened. Also used for rate limits.
CREATE TABLE app_event (
    id         BIGSERIAL PRIMARY KEY,
    type       VARCHAR(40)  NOT NULL,
    user_id    BIGINT REFERENCES app_user (id) ON DELETE SET NULL,
    detail     VARCHAR(200),
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_event_type_time ON app_event (type, created_at);
CREATE INDEX idx_event_user_time ON app_event (user_id, created_at);

CREATE TABLE feedback (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT REFERENCES app_user (id) ON DELETE SET NULL,
    rating     INT CHECK (rating BETWEEN 1 AND 5),
    message    TEXT        NOT NULL,
    page       VARCHAR(40),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_feedback_time ON feedback (created_at DESC);
