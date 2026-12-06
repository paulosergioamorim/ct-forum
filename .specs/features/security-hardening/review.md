# Review: security-hardening (at 913df30, plus the uncommitted plan.md line)

## Verdict

Implemented and correct for the five points the user accepted, with one small defect in the production realm file (below). `./gradlew test` in `packages/api` passes (exit 0, all suites, real Postgres and Keycloak containers). No screen, so no captures. Nothing was mutated and no data was touched; the realm criteria 16-19 were checked by reading, as agreed.

## Request, sentence by sentence

- "forum-e2e fica só para dev": `forum-e2e` is only in `forum-realm.json`; `forum-realm.prod.json` has no such client and no `users` key. OK.
- "3 ok" (nothing public by accident): the last rule is `authenticated`; only `/health` is `permitAll`; the docs paths are permitted only while `forum.docs.enabled`, and `scalar.enabled` and `springdoc.api-docs.enabled` follow the same switch, default false, `bootRun` and the tests set true. 401 for a stranger and 404 for a signed-in user are tested. OK.
- "4 ok" (production realm): file exists with `sslRequired: external`, `bruteForceProtected` (failureFactor 10, waits), `passwordPolicy: length(10) and notUsername and notEmail`, no users. See problem 1.
- "1 a api só deve aceitar tokens emitidos para ela mesma": the decoder checks `aud` contains `forum.security.audience` (default `forum-api`), on top of issuer and expiry. The mapper `forum-api-audience` is on `forum-web` and `forum-e2e` (dev) and `forum-web` (prod). OK.
- "5 limite alto num intervalo curto": READ 120 and 1 per 250 ms, SEARCH 30 and 1 per 500 ms, separate buckets, staff exempt, `HEAD` counted, export unchanged. Matches the answers "120 de rajada, 4 por segundo; busca separada". OK.
- "docs desligados por padrão", "realm de produção sem teste": both followed (no test for the prod file).

## Criteria and their tests

| Criterion | Test | Would it fail if the rule were wrong? |
| --- | --- | --- |
| 1, 2, 3 | `JwtValidationTest` (list, string, none, empty, other, custom audience), `SecurityTest` (401, `WWW-Authenticate: Bearer`, code, with the real decoder) | Yes: dropping the check or hard-coding the name fails 2 and 3. |
| 4 | `KeycloakLoginTest` criterion 4 reads `aud` of a real `forum-e2e` token; the existing student test then calls `/api/v1/me` with it | Yes for e2e. The `forum-web` mapper is not exercised by any test (same JSON as e2e, checked by reading). |
| 5, 6, 7, 8 | `DocsAccessTest`, `DocsOnTest` | Yes: reverting to `permitAll` fails 5 and 7. |
| 9 | `RateLimitReadTest` (120 pass, 121st 429, `Retry-After: 1`, 249 ms / 250 ms with a moved clock, another user unaffected) | Yes. |
| 10 | same, 30/31, 499/500 ms, read and search independent in both directions | Yes. |
| 11 | same, 3 exports then 429, 120 reads still pass | Yes. |
| 12 | same, 130 reads and 40 searches as MODERATOR and ADMIN | Yes. |
| 13 | same: 10 votes (not 120) then 120 reads pass; 120 `HEAD` then a `GET` is 429 | Yes, the margin is enough (10 + 120 > 120), though the plan says 120 votes. |
| 14 | banned user 120 reads, 121st 429, vote gives 403 `user_banned` | Yes. |
| 15 | `OpenApiContractTest`: every `get /api/v1/*` documents 429 plus the 7 counted writes, nothing else, `getHealth` none | Yes. |
| 16-19 | read, see below | n/a |

`RateLimiterTest` and `RateLimitConfigTest` also pin the routes table (READ, SEARCH, `/health` and `/docs` none, `OPTIONS` none) and the 120/250 ms and 30/500 ms values.

## Production realm (criteria 16-19), by reading

- 16: roles STUDENT, MODERATOR, ADMIN; `forum-web` public, PKCE S256, audience mapper; `forum-api` bearer-only; `verifyEmail: true`; the `@uni.edu.br` pattern is identical to the dev file's user profile. OK.
- 17: no `forum-e2e`, no `users`. OK.
- 18: `sslRequired: external`, brute force protection, password policy of 10 chars and not the username. OK.
- 19: the README section "Seguranca e producao" says to import the prod file, replace `https://forum.example.edu.br`, configure SMTP, and that a dev Keycloak must be re-imported (`down -v`) or given the mapper by hand. OK.

## Problems

1. Minor, `packages/infra/keycloak/forum-realm.prod.json` line 3: `"displayName": "Forum (dev realm - dev-only users and passwords)"` was copied from the dev file. The production login page and admin console would show that title. Evidence: `grep displayName` on the file. Fix: a neutral name (e.g. "Forum").
2. Minor, test gap: the `forum-web` audience mapper (the client the SPA and Scalar use, and the only one in production) has no test; only `forum-e2e` tokens are read. A mistake in that mapper alone would pass the suite. The two JSON blocks are identical today.
3. Cosmetic: criterion 13's example says 120 votes, the test sends 10 (and does not assert their status). The rule is still covered.
4. Housekeeping: `plan.md` has an uncommitted edit (`Review: sent at 913df30`), expected. The prod file carries no SMTP block while `verifyEmail` is true; the README says so, so it is a deploy step, not a defect.

No problem was found with audience validation, the routes table, the authorization order (`/health`, docs, then `anyRequest authenticated`), the limiter, or the OpenAPI changes.
