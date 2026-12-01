-- Full-text search (plan phase-2 door 1): a generated column, so Postgres keeps it equal to the text, existing rows
-- included, with no trigger or backfill. The `portuguese` config stems ("aulas" matches "aula").
ALTER TABLE post
    ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (to_tsvector('portuguese', title || ' ' || body)) STORED;

CREATE INDEX post_search_idx ON post USING GIN (search_vector);
