-- One vote per user and post; user_sub has no foreign key because the profile lives in another module (AD-008 section 2).
-- post.score is moved by `UPDATE post SET score = score + :delta` in the transaction that changes the vote (door 4).
CREATE TABLE post_vote (
    user_sub   uuid        NOT NULL,
    post_id    uuid        NOT NULL REFERENCES post (id),
    value      smallint    NOT NULL CHECK (value IN (-1, 1)),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_sub, post_id)
);
