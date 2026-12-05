-- When a moderator removed the content (plan lgpd door 4); content already removed takes it from the moderation record.
ALTER TABLE post ADD COLUMN removed_at timestamptz;
ALTER TABLE comment ADD COLUMN removed_at timestamptz;

UPDATE post p
SET removed_at = a.removed_at
FROM (
    SELECT target_id, max(created_at) AS removed_at FROM moderation_action WHERE action = 'REMOVE_POST' GROUP BY target_id
) a
WHERE p.id = a.target_id AND p.status = 'REMOVED_BY_MODERATOR';

UPDATE comment c
SET removed_at = a.removed_at
FROM (
    SELECT target_id, max(created_at) AS removed_at FROM moderation_action WHERE action = 'REMOVE_COMMENT' GROUP BY target_id
) a
WHERE c.id = a.target_id AND c.status = 'REMOVED_BY_MODERATOR';
