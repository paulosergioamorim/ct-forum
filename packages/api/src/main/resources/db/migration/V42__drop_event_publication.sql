-- No slice publishes events any more (AD-112): what waits for something outside the database is in `email_outbox`.
DROP TABLE event_publication;
