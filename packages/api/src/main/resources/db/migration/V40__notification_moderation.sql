-- A notification can now tell of a moderator's decision (plan email-notifications door 1): one table for every kind,
-- with the fields that belong to one kind nullable. The two inline CHECKs of V22 are recreated as named constraints
-- (AD-085). Existing rows are REPLY or MENTION with an actor and a post, so none needs a new value.
ALTER TABLE notification DROP CONSTRAINT notification_type_check;
ALTER TABLE notification DROP CONSTRAINT notification_source_type_check;

ALTER TABLE notification ALTER COLUMN actor_sub DROP NOT NULL;
ALTER TABLE notification ALTER COLUMN post_id DROP NOT NULL;
ALTER TABLE notification ADD COLUMN moderation_action text;

ALTER TABLE notification
    ADD CONSTRAINT notification_type_check CHECK (type IN ('REPLY', 'MENTION', 'MODERATION')),
    ADD CONSTRAINT notification_source_type_check CHECK (source_type IN ('POST', 'COMMENT', 'MODERATION_ACTION')),
    ADD CONSTRAINT notification_moderation_action_check
        CHECK (moderation_action IN ('BAN', 'UNBAN', 'REMOVE_POST', 'REMOVE_COMMENT')),
    ADD CONSTRAINT notification_kind_check CHECK (
        (type = 'MODERATION') = (moderation_action IS NOT NULL)
        AND (type = 'MODERATION') = (source_type = 'MODERATION_ACTION')
    );
