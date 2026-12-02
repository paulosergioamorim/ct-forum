# Review - phase 3 rate limit (base 25ba11f .. HEAD 7645625, nothing uncommitted)

## Verdict

The request and all 20 criteria are implemented and correct. No blocking problem. Three minor test-strength notes below.

Method: read request and plan against `RateLimit.kt`, `RateLimitFilter.kt`, `SecurityConfig.kt`, `application.yaml`, `ProblemWriter.kt`, `OpenApiConfig.kt` and every new test. Ran the whole suite on a throwaway copy of `packages/api` (in the session scratchpad, with its own Testcontainers Postgres). The repository, the running data and anything outside it were not touched.

Suite result on the copy: 302 tests, 300 pass, 2 fail. Both failures are `KeycloakLoginTest` (context load: the Keycloak Testcontainer exited with code 1, then "Connection refused"). It is the Keycloak container of this machine, not the rate limit; it was not re-run on the base commit, so treat it as environmental but unconfirmed.

## Request, sentence by sentence

- "Research the next ROADMAP step" / "search the internet" / "yes": the research is in `request.md` and the plan's Sources; the plan's dependency choice (no starter, 8.23.0) follows it. Done.
- Round 1 (only per-user, per-action; counted actions; staff exempt; in-memory plain Bucket4j): all as built. Counted routes are exactly the six; edit, delete, vote removal, moderation, admin and reads are free (free list in `RateLimitActionsTest`). Staff skipped by `ROLE_MODERATOR`/`ROLE_ADMIN` before any bucket exists. Buckets are a `ConcurrentHashMap` of Bucket4j buckets, no starter, no Redis/DB.
- Round 2 (values 3+1/5min, 10+1/30s, 60+1/1s, 5+1/2min, in configuration; every attempt spends a token): values match in `application.yaml` and in the `RateLimitProperties` defaults. The filter runs before the controller, so 400/404/403/409 attempts spend a token.
- ROADMAP item (429, `Retry-After`, stable `code`): 429 `application/problem+json`, `Retry-After`, `code rate_limited`, listed in `ProblemWriter.CODES` and the OpenAPI enum. Per-IP stays out (Phase 4). Correct.

## Criteria and whether the test would catch a wrong rule

| # | Test | Would it fail if the rule were wrong? |
|---|---|---|
| 1 | `RateLimiterTest` crit 1; `RateLimitPostTest` 1 and 4 (201x3, 4th 429, other user 201) | Yes (capacity, per-user key) |
| 2 | `retryAfterSeconds` unit (270, 269.5s, 200ms, 1ns, 300) + HTTP header "270" after 30 s | Yes (ceil, min 1, exact 300) |
| 3 | unit 4:59 -> limited, 5:00 -> allowed; HTTP refill after 270 s | Yes |
| 4 | post count stays 3 after the 429 | Yes |
| 5 | unit: empty POST leaves COMMENT/VOTE/REPORT allowed | Yes |
| 6 | 3 x 400 (empty title) then valid -> 429 | Yes (400 must spend) |
| 7 | unit with `capacity=1` | Yes for capacity; see note 1 for refill-period |
| 8 | 10 x 404, 11th 429, +30 s allowed | Yes |
| 9 | 30 post + 30 comment votes, 61st on either target 429 | Yes (shared bucket) |
| 10 | 3+2 reports, 6th on either target 429 | Yes |
| 11 | 100 x DELETE vote/comment free, then 60 votes still pass | Yes |
| 12 | 204, 409 repeat, 403 own content, then 3 more -> 6th 429 | Yes (409/403 must count) |
| 13 | reflection over `RequestMappingHandlerMapping`: every non-GET route is counted or in the free list, exactly 6 counted | Yes (an unclassified new route fails) |
| 14 | 20 requests each for MODERATOR and ADMIN, `activeBuckets()` unchanged | Yes |
| 15 | 20 requests without token -> 401, no bucket | Yes |
| 16 | bucket emptied, then banned -> 403 `user_banned`; banned x20 then unban, 9 more still pass | Yes (order and no spend) |
| 17 | empty bucket + invalid body -> 429 | Yes |
| 18 | `evictIdle`: partial bucket stays, full is dropped, new one starts full | Yes |
| 19 | 16 threads behind a barrier, 1 token -> exactly 1 allowed | Yes (unit level, on `RateLimiter`) |
| 20 | `OpenApiContractTest`: 429 on exactly the six, Retry-After header, problem schema, enum has `rate_limited`; plus the stale-spec test | Yes |

Extra check I ran on the copy (probe test, removed afterwards): bypass attempts on the comments route. `;a=b`, `%2e` -> 400, trailing slash -> 404 (unmapped), `//` -> still counted (429). The filter matches on `requestURI`, and none of these reached the controller unlimited.

## Notes (none block)

1. Config binding is weakly proven. The YAML values equal the data-class defaults, so a broken `refill-period` binding (wrong kebab key) would not fail any test; only `capacity` is proven, because `IntegrationTest` overrides it to 1,000,000. Criterion 7's example ("capacity 1 in test config -> 2nd post refused") is tested at unit level on the properties object, not through Spring binding.
2. Criterion 19 (concurrency) and the `evictIdle` race are tested only on `RateLimiter`, not over HTTP. That matches the plan's test shape and the compute-based implementation is sound.
3. `evictIdle` is on `@Scheduled` (1 min) and `@EnableScheduling` is enabled globally; no test runs the scheduler itself, only the method. Acceptable; the schedule wiring is untested.

Other observations: AD-033 is recorded in `STATE.md` and consistent with the code; `openapi.json` is regenerated and passes the staleness test; the plan header says "Review: sent at 094f2e8", which predates this review (expected).
