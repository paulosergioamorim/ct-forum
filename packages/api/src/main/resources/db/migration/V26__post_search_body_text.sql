-- Search reads the text, not the Markdown, so the address of a link is not found (plan markdown door 4). The column is
-- rebuilt, as in V12, because a generated expression cannot be altered.
DROP INDEX post_search_idx;
ALTER TABLE post DROP COLUMN search_vector;
ALTER TABLE post
    ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (to_tsvector('portuguese_unaccent', title || ' ' || body_text)) STORED;

CREATE INDEX post_search_idx ON post USING GIN (search_vector);
