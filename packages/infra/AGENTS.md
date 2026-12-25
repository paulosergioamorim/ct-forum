# AGENTS.md (packages/infra)

Infra-only guidance: the local stack, Keycloak and how the pieces authenticate each other. The monorepo context and the workflow are in the root `AGENTS.md`.

## Contents

- `docker-compose.yml`: Postgres 18-alpine with databases `forum` and `keycloak`, Keycloak 26.8, Mailpit, RustFS 1.0.7 with the private bucket `forum-attachments`, created with its CORS rule by `rustfs/init-bucket.sh`.
- `keycloak/forum-realm.json`: realm `forum`.
- `keycloak/theme/forum`: the login theme, mounted at `/opt/keycloak/themes/forum`.
- `postgres/init-keycloak.sql`: creates the `keycloak` database; runs only on an empty data volume.

## Local stack

`docker compose -f packages/infra/docker-compose.yml up -d`. Keycloak is at http://localhost:8180 (admin/admin). Dev users `student`, `moderator`, `admin` (password = username).

The API and the SPA run in containers only under the profile `full`: `docker compose -f packages/infra/docker-compose.yml --profile full up -d --build` (use `--profile full` on `down` too). Caddy (`caddy/Caddyfile`) serves the SPA at http://localhost:5173 and forwards the API and the attachments, so the API publishes no port; stop `pnpm dev` first, as both use 5173.

Realm `forum` is imported from `keycloak/forum-realm.json` only when it does not exist yet. Keycloak stores its data in the `keycloak` database of the same Postgres instance, so it survives container recreation. To re-import after editing the realm file run `docker compose -f packages/infra/docker-compose.yml down -v` (wipes the Postgres volume, API data included) or change the realm in the admin console.

## Authentication

- Keycloak issues the tokens. The API is an OAuth2 resource server and the SPA a public client (Authorization Code + PKCE); never embed client secrets in the SPA.
- Clients: `forum-web` (public, PKCE S256, used by the SPA and the Scalar page), `forum-api` (bearer-only), `forum-api-mailer` (client credentials, read-only), `forum-e2e` (dev-only, direct access grants for tests; absent from `forum-realm.prod.json`, which is the realm production imports, AD-065).
- The API accepts only tokens whose `aud` has `forum-api`, which a mapper on `forum-web` and `forum-e2e` adds.
- The API holds one Keycloak credential: the client `forum-api-mailer` (service account limited to `view-users`, scope `kc-admin-api`), used by the `email` slice to read an address by `sub` (AD-107) and the addresses of the group `admins` (AD-110). Its secret is `forum-api-mailer-secret` in the dev realm; production sets its own in `KEYCLOAK_MAILER_CLIENT_SECRET`. Nothing else: the user of a deleted account is removed by hand in the console and confirmed to the API (AD-062).
- An administrator is made by joining the group `admins`, which grants the role `ADMIN`. Its enabled members are emailed when an account is erased. No direct role and no subgroups: both make an administrator who is not emailed (AD-110).
- Registration requires an `@uni.edu.br` email (declarative user profile `pattern` validator).
