-- One case per reported target while it is open; the queue groups reports by case (plan phase-2 door 4).
-- target_id has no foreign key: it points at a post or a comment of another module, by id only (AD-021).
CREATE TABLE report_case (
    id          uuid        PRIMARY KEY,
    target_type text        NOT NULL,
    target_id   uuid        NOT NULL,
    status      text        NOT NULL DEFAULT 'OPEN',
    resolution  text,
    resolved_by uuid,
    resolved_at timestamptz,
    created_at  timestamptz NOT NULL
);

-- At most one OPEN case per target, even under concurrent first reports.
CREATE UNIQUE INDEX report_case_open_target_idx ON report_case (target_type, target_id) WHERE status = 'OPEN';
-- Resolved cases, newest first.
CREATE INDEX report_case_resolved_idx ON report_case (resolved_at DESC, id DESC) WHERE status = 'RESOLVED';

-- target_type and target_id are copied from the case so that one user reports a target once, across cases.
CREATE TABLE report (
    id           uuid         PRIMARY KEY,
    case_id      uuid         NOT NULL REFERENCES report_case (id),
    target_type  text         NOT NULL,
    target_id    uuid         NOT NULL,
    reporter_sub uuid         NOT NULL,
    reason       text         NOT NULL,
    details      varchar(300),
    created_at   timestamptz  NOT NULL,
    UNIQUE (reporter_sub, target_type, target_id)
);

CREATE INDEX report_case_idx ON report (case_id);
