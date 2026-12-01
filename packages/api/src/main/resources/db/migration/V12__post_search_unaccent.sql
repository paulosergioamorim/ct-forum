-- Accent-insensitive search: `portuguese_unaccent` is `portuguese` with `unaccent` in front of the stemmer, so
-- "calculo" matches "cálculo" and the other way round. The config name is a literal, so the generated column stays
-- immutable. The column is rebuilt (the table is rewritten once) because a generated expression cannot be altered.
CREATE EXTENSION IF NOT EXISTS unaccent;

CREATE TEXT SEARCH CONFIGURATION portuguese_unaccent (COPY = portuguese);
ALTER TEXT SEARCH CONFIGURATION portuguese_unaccent
    ALTER MAPPING FOR hword, hword_part, word WITH unaccent, portuguese_stem;

DROP INDEX post_search_idx;
ALTER TABLE post DROP COLUMN search_vector;
ALTER TABLE post
    ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (to_tsvector('portuguese_unaccent', title || ' ' || body)) STORED;

CREATE INDEX post_search_idx ON post USING GIN (search_vector);
