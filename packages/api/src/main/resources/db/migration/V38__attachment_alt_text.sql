-- What a reader who cannot see an image is told instead of it: written by the author, only for an image (plan web-image-preview door 1).
ALTER TABLE attachment
    ADD COLUMN alt_text text,
    ADD CONSTRAINT attachment_alt_text_check CHECK (char_length(alt_text) <= 300);
