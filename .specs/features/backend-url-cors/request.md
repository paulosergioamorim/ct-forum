# Request: backend-url-cors

User, verbatim, in order:

> a url do backend também deve ser uma variável de ambiente VITE_BACKEND_URL

> faça o plano com VITE_BACKEND_URL e CORS na API

Context of the conversation (user's words and the settled facts):

- The web client calls the API at `window.location.origin` today and `packages/web/vite.config.ts` proxies `/api` to `http://localhost:8080` in `pnpm dev`; the proxy does not exist in a production build.
- User: "mas ai você está supondo que eu vou servir estaticamente o frontend e o backend no mesmo lugar" - production may serve the SPA and the API from different origins (e.g. `https://forum.uni.edu.br` and `https://api.forum.uni.edu.br`), with no reverse proxy joining them.
- Chosen design (user: "faça o plano com VITE_BACKEND_URL e CORS na API"): the client uses `VITE_BACKEND_URL` (host only, no `/api`; build-time) as its `baseURL`; the dev proxy and the hardcoded `localhost:8080` leave the web code; the API answers CORS for configured origins.
- The API has no CORS today; attachments already go from the browser straight to the object store, whose CORS rule is in `packages/infra/rustfs/cors.json`.

## Answers

- Default of the allowed origins: "Vazio: nenhuma origem (Recomendado)" - with `FORUM_CORS_ALLOWED_ORIGINS` unset the API sends no CORS header; `bootRun` and the tests that need it set `http://localhost:5173`.
- Dev proxy: "Sim, remover (Recomendado)" - `pnpm dev` calls the API directly at `VITE_BACKEND_URL=http://localhost:8080` from `.env.development`; the proxy leaves `vite.config.ts`.
- Origin not in the list: "Padrão do Spring (Recomendado)" - Spring's own 403 `Invalid CORS request`, no CORS headers, not a documented route.
