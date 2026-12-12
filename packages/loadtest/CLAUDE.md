# CLAUDE.md (packages/loadtest)

Load tests for the API with Gatling (Kotlin DSL), a Gradle build of its own (the daemon runs on Java 26, `gradle/gradle-daemon-jvm.properties`). The monorepo context and the workflow are in the root `CLAUDE.md`, the stack in `packages/infra/CLAUDE.md`.

## Commands

Run from `packages/loadtest`:

| Task | Command |
| --- | --- |
| Start the stack with the rate limits lifted | `docker compose -f ../infra/docker-compose.yml -f docker-compose.yml --profile full up -d --build` |
| Run a simulation | `./gradlew gatlingRun --simulation br.edu.ctforum.loadtest.simulations.SmokeSimulation` |
| Read load (seeds first, fails above 1% failed requests) | `./gradlew gatlingRun --simulation br.edu.ctforum.loadtest.simulations.LoadSimulation` |
| Stress: doubles the rate at each step, exits 0 whatever the errors (only a failed seed fails it) | `./gradlew gatlingRun --simulation br.edu.ctforum.loadtest.simulations.StressSimulation` |
| Keycloak login alone, no API and no cache | `./gradlew gatlingRun --simulation br.edu.ctforum.loadtest.simulations.KeycloakSimulation` |
| Report | `build/reports/gatling/<simulation>-<timestamp>/index.html` |

A simulation exits non-zero when its assertion fails.

## Conventions

- Environment: `LOADTEST_BASE_URL` (default `http://localhost:8080`, the API itself, not Caddy; this directory's `docker-compose.yml` publishes the port), `LOADTEST_KEYCLOAK_URL` (default `http://localhost:8180`), `LOADTEST_USERS` (default `student,moderator,admin`; the password of a dev user is its name).
- `StressSimulation` reads and writes, no more: `LOADTEST_STRESS_STEPS` (default `5`), `LOADTEST_STRESS_STEP_SECONDS` (`60`) and `LOADTEST_STRESS_USERS_PER_SECOND` (`10` at the first step, doubled at each one; writes arrive at a quarter of it). The errors of each step are in the report under the group `step n`. The login is outside the `step n` group, so a step shows the API alone.
- `KeycloakSimulation` asks for `LOADTEST_KEYCLOAK_LOGINS_PER_SECOND` (default `20`) tokens per second during `LOADTEST_DURATION_SECONDS`, as the users of `LOADTEST_USERS`, and fails above 1% failed requests. Each login is followed by a read of the realm's `.well-known/openid-configuration` and `protocol/openid-connect/certs`, what the API reads to validate a token (not `userinfo`: the API does not call it, and the `forum-e2e` token is refused there with 403). Keycloak runs in `start-dev` mode here, so its numbers are not a production estimate.
- `LOADTEST_UPLOADS_PER_SECOND` (default `2`): `student` asks for an upload, sends `bodies/pixel.png` to the signed RustFS url, confirms and posts with it. `LOADTEST_REPORTERS` (default `10`, at most `LOADTEST_VOTERS`): `voter-k` reports the k-th seeded post, then `moderator` finds the case in the open queue and dismisses it.
- `LOADTEST_USERS_PER_SECOND` (default `20`) and `LOADTEST_DURATION_SECONDS` (default `60`) set the arrival rate of the reads of `LoadSimulation`; `LOADTEST_WRITES_PER_SECOND` (default `5`) that of the writes (a post and a comment, as `student`); `LOADTEST_VOTERS` (default `50`) is how many different students (`voter-1` ... `voter-N`, password = username) vote on and unvote the same post at once. The seed creates them through the Keycloak admin API (`LOADTEST_KEYCLOAK_ADMIN`, default `admin`, password the same) and takes a 409 from an earlier run as done.
- The seed (`Seed.kt`) runs before the load as `admin` (only ADMIN creates categories): 3 categories, 200 posts, 5 comments per post, with slugs that carry the run time so a second run does not collide. Its ids stay in memory (`Seed`) for the scenarios. Each seed request, and the upload to the storage and the moderation requests, has its own zero-failure assertion (`mustNotFail` in `LoadSimulation`), because a few requests lost are invisible in the global percentage.
- A request that Gatling cannot build (a missing session attribute) is not a failed request and no assertion sees it: look at the errors table of the run.
- A token is cached per user until 30 s before it expires (`Auth.kt`), so the load on Keycloak is a login per user every few minutes, not one per virtual user. `KeycloakSimulation` is the one that exercises the login itself.
- The token comes from the dev client `forum-e2e`, which the production realm does not have (AD-065): this runs against the local stack only.
- `docker-compose.yml` only lifts the limits of AD-033 (`FORUM_RATELIMIT_<ACTION>_CAPACITY`), so a run measures the API, not the limiter. A 429 means the stack was started without it.
- The `Authorization` header is set per request (`authorized`), not on the protocol: the login request has no token yet.
