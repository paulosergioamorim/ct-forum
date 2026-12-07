# Backend URL and CORS

**Approved**: 2026-12-07 - user: "ok"
**Settled mid-build:** none
**Review:** pending
**Fix pass:** pending

## Problem

The web client reaches the API only through `window.location.origin`, relying on the Vite dev proxy (proxy: { '/api': 'http://localhost:8080' } in `packages/web/vite.config.ts`), which does not exist in a production build. A SPA and an API served from different origins (https://forum.uni.edu.br, https://api.forum.uni.edu.br) cannot talk today: the client would call the SPA's own host, and the API sends no CORS header, so a browser blocks every call that carries `Authorization`. Whoever deploys has no variable to say where the API is, and `localhost:8080` is written in code. The user: "a url do backend também deve ser uma variável de ambiente VITE_BACKEND_URL".

After this ships, the client calls the URL in `VITE_BACKEND_URL` (fixed at build time, host only) and the API answers browsers from the origins listed in `FORUM_CORS_ALLOWED_ORIGINS`, so SPA and API can live on different hosts without a reverse proxy; in dev the SPA at `localhost:5173` calls the API at `localhost:8080` directly.

## Shape

Reuses `src/lib/env.ts` for validating the new variable, the client's `configureClient` for the base URL, and Spring Security's own CORS support in the existing `SecurityConfig`. The rules that change an outcome (which origin may call, which methods and headers, the URL accepted as the backend) run in `CorsProperties`/`parseEnv`, tested without a browser: MockMvc against the real filter chain, and `env.test.ts`.

1. browser (SPA at an allowed origin) -> sends `OPTIONS /api/v1/**` with `Origin` and `Access-Control-Request-*` (a bearer token makes every call "non-simple")
2. `SecurityConfig` (exists) -> `cors { }` runs Spring's `CorsFilter` first in the chain, before the bearer token is read, using `CorsConfigurationSource` (new)
3. `CorsProperties` (new) -> `forum.cors.allowed-origins` (list, env `FORUM_CORS_ALLOWED_ORIGINS`, default empty) builds the configuration: exact origins, methods `GET POST PUT PATCH DELETE`, headers `Authorization` and `Content-Type`, no credentials, preflight cached 3600 s
4. out: preflight 200 with the Access-Control-Allow headers, or 403 without them when the origin is not listed
5. `parseEnv` (exists) -> reads `VITE_BACKEND_URL`, absolute http(s) URL, without trailing slash; `configureClient` (exists) -> `baseURL: env.VITE_BACKEND_URL`
6. the real call runs with the bearer token and the response carries the allowed origin header

```mermaid
sequenceDiagram
    participant E as parseEnv
    participant W as configureClient
    participant S as SecurityConfig
    participant C as CorsConfigurationSource
    participant P as CorsProperties
    E->>W: 5. VITE_BACKEND_URL as baseURL
    W->>S: 1. OPTIONS /api/v1/me (Origin, Request-Method, Request-Headers)
    S->>C: 2. which origins may call?
    C->>P: 3. forum.cors.allowed-origins
    C-->>W: 4. 200 with Allow headers (or 403)
    W->>S: 6. GET /api/v1/me with Bearer token
    S-->>W: 6. 200 with the allowed origin header
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | none; no term changes meaning |
| stored data | nothing to migrate |
| readers | `packages/web/vite.config.ts` loses `proxy` and `localhost:8080`; `.env.development` gains `VITE_BACKEND_URL`; `application.yaml`, `bootRun` in `build.gradle.kts`, `packages/api/CLAUDE.md`, `packages/web/CLAUDE.md` and `README.md` name the two variables |

Data: none - configuration only, no stored entity is touched.

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `OPTIONS /api/v1/**` (preflight) | `Origin`, `Access-Control-Request-Method`, `Access-Control-Request-Headers` | `Access-Control-Allow-Origin`, `-Methods`, `-Headers`, `-Max-Age` | `200`; `403` `Invalid CORS request` (Spring's body, not a `ProblemDetail`) when the origin is not listed | anyone, no token; not a documented route, so `openapi.json` does not change |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| Web build variable | VITE_BACKEND_URL=https://api.forum.uni.edu.br (host only, no `/api`, no trailing slash), set when `vite build` runs | runtime `config.js` read at start: one more async step before render and a file the server must generate; the user chose the build variable |
| API setting | `forum.cors.allowed-origins`, env `FORUM_CORS_ALLOWED_ORIGINS`, comma-separated exact origins, default empty (no CORS) | allowing http://localhost:5173 by default: a deployed API without the variable would accept it; user: "Vazio: nenhuma origem" |
| Calls without proxy | the SPA calls the API origin directly; no `/api` proxy in dev or build | keeping the Vite proxy in dev: leaves `localhost:8080` in code and never exercises CORS before production; user: "Sim, remover" |

- Nothing else in this change is hard to reverse

## Criteria

### S1: the API answers browsers from the configured origins (P1)

The API sends CORS headers for the origins in `forum.cors.allowed-origins` and for no one else.

**Acceptance Criteria**

1. WHEN a browser sends `OPTIONS /api/v1/me` with Origin: http://localhost:5173, `Access-Control-Request-Method: GET`, `Access-Control-Request-Headers: authorization` and the origin is configured THEN the system SHALL answer `200` with Access-Control-Allow-Origin: http://localhost:5173, `Access-Control-Allow-Methods` listing `GET`, `Access-Control-Allow-Headers` listing `authorization`, `Access-Control-Max-Age: 3600` and no `Access-Control-Allow-Credentials`, without a token
2. WHEN a configured origin calls `GET /api/v1/me` with a valid token THEN the system SHALL answer as before and add `Access-Control-Allow-Origin` with that origin
3. IF the `Origin` of a preflight or of a call is not configured THEN the system SHALL answer `403` and send no `Access-Control-Allow-Origin`
   - configured https://forum.uni.edu.br: https://forum.uni.edu.br → `200`; http://forum.uni.edu.br (other scheme) → `403`; https://forum.uni.edu.br.evil.example → `403`; https://forum.uni.edu.br:8443 (other port) → `403`
4. WHILE `forum.cors.allowed-origins` is empty the system SHALL send no `Access-Control-Allow-Origin` to any origin, and a call without an `Origin` header SHALL behave as before
5. WHEN two origins are configured, comma-separated, THEN the system SHALL accept each one and refuse any other
6. WHEN a preflight asks for `PUT`, `PATCH` or `DELETE` THEN the system SHALL allow it; WHEN it asks for `TRACE` or a header outside `Authorization` and `Content-Type` THEN the system SHALL refuse it with `403`
7. WHEN the API runs with `bootRun` THEN it SHALL allow http://localhost:5173 (`FORUM_CORS_ALLOWED_ORIGINS` set in `build.gradle.kts`, next to `FORUM_DOCS_ENABLED`)

### S2: the web client calls `VITE_BACKEND_URL` (P1)

8. WHEN `VITE_BACKEND_URL` is missing, empty, or not an absolute http or https URL THEN the system SHALL throw an error naming `VITE_BACKEND_URL` when the app starts
   - http://localhost:8080 → accepted; https://api.forum.uni.edu.br → accepted; `/api` → error; an empty value → error; `localhost:8080` → error
9. WHEN `VITE_BACKEND_URL` ends with a slash THEN the system SHALL use it without the trailing slash
   - http://localhost:8080/ → http://localhost:8080
10. WHEN the client is configured THEN the system SHALL use `env.VITE_BACKEND_URL` as `baseURL`, and `window.location.origin` SHALL no longer be the API address (`client.test.ts`)
11. The system SHALL hold no `localhost:8080` and no `proxy` in `vite.config.ts` or under `src`; the address lives in the file .env.development, which the schema accepts (`env.test.ts`)
12. The system SHALL document both variables: the API's in `packages/api/CLAUDE.md` Environment and `README.md`, the web's in `packages/web/CLAUDE.md` and `README.md` (that a production build needs `VITE_BACKEND_URL`, and the API needs the SPA's origin in `FORUM_CORS_ALLOWED_ORIGINS`)

### S3: dev works through the real path (P1)

13. WHEN the student signs in at http://localhost:5173 with the API at http://localhost:8080 THEN the system SHALL load the feed, open a post, vote, comment, edit and delete a comment, and attach a file, every API call going to http://localhost:8080 and no CORS error in the console
14. WHEN `pnpm check` and `./gradlew build` run THEN the system SHALL pass with no test removed or weakened

## Out of scope

| Excluded | Why |
| --- | --- |
| Production URLs in `forum-realm.prod.json` and `rustfs/cors.json` | the production hosts are not known; the README says what to add |
| Validating the value of `FORUM_CORS_ALLOWED_ORIGINS` (wildcards, paths) | exact origins are the rule; the operator owns the value |
| Runtime `config.js` | the user chose a build variable |
| A reverse proxy or Caddyfile | the point is to work without one |
| CORS for `/docs` and `/v3/api-docs` | Scalar is served by the API on its own origin |
| Exposed response headers | the client reads none (no `Retry-After`, no `Location`) |
| A `ProblemDetail` for a refused origin | user: "Padrão do Spring" |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Allowed methods and headers | `GET POST PUT PATCH DELETE`; `Authorization`, `Content-Type` | the API maps exactly these methods; the client sends these two headers | n |
| Preflight cache | 3600 s | Chromium caps it lower anyway; fewer round trips | n |
| Credentials | not allowed | the API is bearer-token only; no cookies | n |
| Trailing slash on `VITE_BACKEND_URL` | removed, not rejected | an operator typo should not break every call with `//api` | n |
| Test value of the origin | each CORS test sets its own via `@TestPropertySource` | the default must stay empty so no other test changes | n |
| Default of the origins | empty | user: "Vazio: nenhuma origem (Recomendado)" | y |
| Dev proxy | removed | user: "Sim, remover (Recomendado)" | y |
| Refused origin | Spring's 403 | user: "Padrão do Spring (Recomendado)" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source (no screen source; the user's request binds, no capture came with it).

## Sources

- user request in `request.md`, the conversation on proxy, origins and `VITE_BACKEND_URL` - binding - what is built and what is left out
