-- One vote per user and comment; user_sub has no foreign key because the profile lives in another module (AD-008 section 2).
-- comment.score is moved by `UPDATE comment SET score = score + :delta` in the transaction that changes the vote (door 4).
CREATE TABLE comment_vote (
    user_sub   uuid        NOT NULL,
    comment_id uuid        NOT NULL REFERENCES comment (id),
    value      smallint    NOT NULL CHECK (value IN (-1, 1)),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_sub, comment_id)
);
