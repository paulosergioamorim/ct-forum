-- author_sub has no foreign key to user_profile: another module's aggregate is referenced by id only (AD-008 section 2).
-- A root has parent_id NULL and root_id = id; a comment never changes parent (plan phase-1 door 3).
CREATE TABLE comment (
    id         uuid          PRIMARY KEY,
    post_id    uuid          NOT NULL REFERENCES post (id),
    parent_id  uuid          REFERENCES comment (id),
    root_id    uuid          NOT NULL REFERENCES comment (id),
    depth      smallint      NOT NULL CHECK (depth BETWEEN 1 AND 6),
    author_sub uuid          NOT NULL,
    body       varchar(5000) NOT NULL,
    status     text          NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DELETED_BY_AUTHOR', 'REMOVED_BY_MODERATOR')),
    score      int           NOT NULL DEFAULT 0,
    created_at timestamptz   NOT NULL,
    edited_at  timestamptz
);

-- Roots of a post by cursor (ordered by id), and whole subtrees by root_id.
CREATE INDEX comment_post_roots_idx ON comment (post_id, id) WHERE parent_id IS NULL;
CREATE INDEX comment_root_idx ON comment (root_id, id);
