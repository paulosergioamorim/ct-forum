CREATE TABLE user_profile (
    sub        uuid         PRIMARY KEY,
    nickname   varchar(30)  NOT NULL,
    created_at timestamptz  NOT NULL
);

CREATE UNIQUE INDEX user_profile_nickname_lower_uk ON user_profile (lower(nickname));
