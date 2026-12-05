-- One deletion request per account (plan lgpd door 2). A row with erased_at makes every request of the sub answer 401.
-- pseudonym is what replaces the sub in every other table (door 3); it is chosen when the request is made.
CREATE TABLE account_deletion (
    sub                 uuid        PRIMARY KEY,
    pseudonym           uuid        NOT NULL UNIQUE,
    requested_at        timestamptz NOT NULL,
    effective_at        timestamptz NOT NULL,
    erased_at           timestamptz,
    identity_deleted_at timestamptz,
    erase_content       boolean     NOT NULL
);

CREATE INDEX account_deletion_due_idx ON account_deletion (effective_at);
