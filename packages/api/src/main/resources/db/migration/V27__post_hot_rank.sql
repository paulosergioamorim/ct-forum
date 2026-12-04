-- Feed `hot` (AD-045): votes and age in one value that changes only with `score`, so it can be stored and indexed.
-- Ten times the score weighs as much as being one day (86400 s) newer. `extract(epoch FROM created_at)` is not
-- IMMUTABLE for timestamptz, the difference to a fixed instant is.
ALTER TABLE post ADD COLUMN hot_rank float8 NOT NULL GENERATED ALWAYS AS (
    sign(score) * log(greatest(abs(score), 1)::float8)
    + extract(epoch FROM created_at - TIMESTAMPTZ '2026-01-01 00:00:00+00')::float8 / 86400
) STORED;

CREATE INDEX post_category_hot_idx ON post (category_id, hot_rank DESC, id DESC);
