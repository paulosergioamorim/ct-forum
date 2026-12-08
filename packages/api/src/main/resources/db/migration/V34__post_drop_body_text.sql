-- The search reads the body as written again, so `body_text` is not kept (it was added by V24 and read by V26). The
-- vector is rebuilt, as in V26, because a generated expression cannot be altered.
DROP INDEX post_search_idx;
ALTER TABLE post DROP COLUMN search_vector;
ALTER TABLE post DROP COLUMN body_text;
ALTER TABLE post
    ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (to_tsvector('portuguese_unaccent', title || ' ' || body)) STORED;

CREATE INDEX post_search_idx ON post USING GIN (search_vector);
