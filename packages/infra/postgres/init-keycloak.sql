-- Runs once, when the Postgres data directory is first created (dev-only credentials).
CREATE ROLE keycloak LOGIN PASSWORD 'keycloak';
CREATE DATABASE keycloak OWNER keycloak;
