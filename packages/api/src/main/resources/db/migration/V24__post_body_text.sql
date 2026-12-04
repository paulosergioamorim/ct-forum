-- The body as it reads (plan markdown door 4). Existing posts are filled by V25, which reads Markdown as the application
-- does; V26 then derives the search vector from it.
ALTER TABLE post
    ADD COLUMN body_text text NOT NULL DEFAULT '';
