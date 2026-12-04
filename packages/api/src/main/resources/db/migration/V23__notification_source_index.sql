-- Who was already told about one post or comment, read before adding mentions (the cap of 10 per content).
CREATE INDEX notification_source_idx ON notification (source_type, source_id);
