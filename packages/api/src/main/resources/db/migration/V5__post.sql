-- author_sub has no foreign key to user_profile: another module's aggregate is referenced by id only (AD-008 section 2).
CREATE TABLE post (
    id          uuid           PRIMARY KEY,
    category_id uuid           NOT NULL REFERENCES category (id),
    author_sub  uuid           NOT NULL,
    title       varchar(150)   NOT NULL,
    body        varchar(10000) NOT NULL DEFAULT '',
    status      text           NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DELETED_BY_AUTHOR', 'REMOVED_BY_MODERATOR')),
    score       int            NOT NULL DEFAULT 0,
    created_at  timestamptz    NOT NULL,
    edited_at   timestamptz
);

-- Feed keyset indexes (door 6): `new` is ordered by id, `top` by score then id, both inside one category.
CREATE INDEX post_category_new_idx ON post (category_id, id DESC);
CREATE INDEX post_category_top_idx ON post (category_id, score DESC, id DESC);
