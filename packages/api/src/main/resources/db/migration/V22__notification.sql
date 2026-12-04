-- One notification per recipient and source content (plan notificacao-mencao door 4). Users and content are
-- referenced by id only, with no foreign key into another module's tables (AD-021).
CREATE TABLE notification (
    id            uuid        PRIMARY KEY,
    recipient_sub uuid        NOT NULL,
    actor_sub     uuid        NOT NULL,
    type          text        NOT NULL CHECK (type IN ('REPLY', 'MENTION')),
    source_type   text        NOT NULL CHECK (source_type IN ('POST', 'COMMENT')),
    source_id     uuid        NOT NULL,
    post_id       uuid        NOT NULL,
    created_at    timestamptz NOT NULL,
    read_at       timestamptz,
    UNIQUE (recipient_sub, source_type, source_id)
);

-- A recipient's list, newest first.
CREATE INDEX notification_recipient_idx ON notification (recipient_sub, id DESC);
-- The unread count and "mark all as read".
CREATE INDEX notification_unread_idx ON notification (recipient_sub) WHERE read_at IS NULL;
