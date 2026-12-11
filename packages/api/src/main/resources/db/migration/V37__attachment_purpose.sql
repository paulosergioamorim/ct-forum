-- A file is either of a post or the avatar of its owner (plan profile door 3). An avatar has no post and is in use while
-- LINKED; one owner has at most one in use.
ALTER TABLE attachment
    ADD COLUMN purpose text NOT NULL DEFAULT 'POST',
    ADD CONSTRAINT attachment_purpose_check CHECK (purpose IN ('POST', 'AVATAR'));

CREATE UNIQUE INDEX attachment_avatar_owner_idx ON attachment (owner_sub) WHERE purpose = 'AVATAR' AND status = 'LINKED';
