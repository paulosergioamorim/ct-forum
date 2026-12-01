CREATE TABLE moderation_action (
    id          uuid        PRIMARY KEY,
    actor_sub   uuid        NOT NULL,
    action      text        NOT NULL,
    target_type text        NOT NULL,
    target_id   uuid        NOT NULL,
    reason      text,
    created_at  timestamptz NOT NULL
);

CREATE INDEX moderation_action_target_idx ON moderation_action (target_type, target_id);
