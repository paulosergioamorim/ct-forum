-- What an account switched off (plan email door 1). No row means on, so a new type is on for everyone with no backfill.
-- Accounts are referenced by id only, with no foreign key into another module's tables (AD-021).
CREATE TABLE email_preference (
    sub     uuid    PRIMARY KEY,
    enabled boolean NOT NULL
);

CREATE TABLE email_type_preference (
    sub     uuid    NOT NULL,
    type    text    NOT NULL,
    enabled boolean NOT NULL,
    PRIMARY KEY (sub, type),
    CONSTRAINT email_type_preference_type_check CHECK (type IN ('REPLY', 'MENTION', 'MODERATION'))
);
