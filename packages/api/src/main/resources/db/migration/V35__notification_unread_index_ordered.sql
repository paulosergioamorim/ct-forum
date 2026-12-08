-- The unread list is read newest first (AD-087): with `id DESC` in the index the planner reads it in order.
DROP INDEX notification_unread_idx;
CREATE INDEX notification_unread_idx ON notification (recipient_sub, id DESC) WHERE read_at IS NULL;
