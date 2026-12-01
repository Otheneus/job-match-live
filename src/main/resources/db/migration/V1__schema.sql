CREATE TABLE analysis (
    id          BIGSERIAL PRIMARY KEY,
    job_title   VARCHAR(200) NOT NULL DEFAULT '',
    company     VARCHAR(200) NOT NULL DEFAULT '',
    job_text    TEXT         NOT NULL,
    cv_text     TEXT         NOT NULL,
    score       INT          NOT NULL CHECK (score BETWEEN 0 AND 100),
    coverage    INT          NOT NULL CHECK (coverage BETWEEN 0 AND 100),
    llm_score   INT          NOT NULL CHECK (llm_score BETWEEN 0 AND 100),
    result_json TEXT         NOT NULL,
    provider    VARCHAR(40)  NOT NULL,
    model       VARCHAR(80)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_analysis_created ON analysis (created_at DESC);

CREATE TABLE job_application (
    id                BIGSERIAL PRIMARY KEY,
    company           VARCHAR(200)  NOT NULL,
    role              VARCHAR(200)  NOT NULL,
    link              VARCHAR(1000),
    notes             TEXT,
    status            VARCHAR(20)   NOT NULL
        CHECK (status IN ('APPLIED', 'TEST', 'INTERVIEW', 'OFFER', 'REJECTED')),
    analysis_id       BIGINT REFERENCES analysis (id) ON DELETE SET NULL,
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    status_changed_at TIMESTAMPTZ   NOT NULL
);
CREATE INDEX idx_application_status ON job_application (status);

CREATE TABLE status_change (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT      NOT NULL REFERENCES job_application (id) ON DELETE CASCADE,
    from_status    VARCHAR(20),
    to_status      VARCHAR(20) NOT NULL,
    note           VARCHAR(500),
    changed_at     TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_status_change_app ON status_change (application_id, changed_at);
