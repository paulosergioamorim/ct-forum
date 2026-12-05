-- A pseudonym is a user_profile row that no account owns, marked deleted (plan lgpd door 3). Every one shows the same
-- nickname, so uniqueness applies to unmarked rows only.
ALTER TABLE user_profile ADD COLUMN deleted boolean NOT NULL DEFAULT false;

DROP INDEX user_profile_nickname_lower_uk;
CREATE UNIQUE INDEX user_profile_nickname_lower_uk ON user_profile (lower(nickname)) WHERE NOT deleted;
