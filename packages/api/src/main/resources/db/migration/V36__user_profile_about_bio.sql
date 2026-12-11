-- What a user says about themselves (plan profile door 2). Both are NULL while empty: an existing user has neither.
ALTER TABLE user_profile
    ADD COLUMN about varchar(160),
    ADD COLUMN bio   text,
    ADD CONSTRAINT user_profile_about_check CHECK (char_length(about) <= 160 AND about !~ E'[\\r\\n]'),
    ADD CONSTRAINT user_profile_bio_check CHECK (char_length(bio) <= 5000);
