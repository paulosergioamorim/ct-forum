-- A file of a post (plan attachments door 2). owner_sub has no foreign key to user_profile: another module's aggregate
-- is referenced by id only. post_id and position are null until a post takes the file.
-- purge_at is when the cleanup may delete object and row, null while the file has no end date; no row goes before
-- upload_expires_at, because until then the upload url can still create the object.
CREATE TABLE attachment (
    id                uuid          PRIMARY KEY,
    owner_sub         uuid          NOT NULL,
    post_id           uuid          REFERENCES post (id),
    position          smallint,
    storage_key       text          NOT NULL UNIQUE,
    file_name         varchar(255)  NOT NULL,
    content_type      text          NOT NULL,
    size              bigint        NOT NULL CHECK (size > 0),
    status            text          NOT NULL CHECK (status IN ('PENDING', 'READY', 'LINKED', 'RETAINED', 'DISCARDED')),
    created_at        timestamptz   NOT NULL,
    upload_expires_at timestamptz   NOT NULL,
    purge_at          timestamptz
);

CREATE INDEX attachment_post_idx ON attachment (post_id, position) WHERE post_id IS NOT NULL;
CREATE INDEX attachment_owner_idx ON attachment (owner_sub);
CREATE INDEX attachment_purge_idx ON attachment (purge_at) WHERE purge_at IS NOT NULL;
