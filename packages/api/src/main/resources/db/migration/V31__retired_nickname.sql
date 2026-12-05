-- Nicknames once held by a deleted account, never given again (plan lgpd door 7): the SHA-256 of the lowercase
-- nickname in UTF-8, linked to nothing.
CREATE TABLE retired_nickname (
    nickname_sha256 bytea PRIMARY KEY
);
