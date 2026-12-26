-- The emails waiting to be sent (AD-112): a row is written in the transaction that causes the email and deleted once it
-- is sent. No recipient and no type means the administrators. Accounts are referenced by id only (AD-021). No index: the
-- table holds what waits for the next few seconds, and the job reads all of it.
CREATE TABLE email_outbox (
    id              uuid        PRIMARY KEY DEFAULT uuidv7(),
    recipient_sub   uuid        NULL,
    actor_sub       uuid        NULL,
    type            text        NULL,
    subject         text        NOT NULL,
    text_body       text        NOT NULL,
    html_body       text        NOT NULL,
    attempts        int         NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL,
    created_at      timestamptz NOT NULL,
    CONSTRAINT email_outbox_recipient_check CHECK ((recipient_sub IS NULL) = (type IS NULL))
);
