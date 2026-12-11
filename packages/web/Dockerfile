# The static files of the SPA behind Caddy, which the compose stack configures.
# Context is `packages/`: the client is generated from the API's spec.
FROM node:22-alpine AS build

WORKDIR /app/web

RUN npm install --global pnpm@12.26.0

COPY web/package.json web/pnpm-lock.yaml web/pnpm-workspace.yaml ./

RUN pnpm install --frozen-lockfile

COPY web .
COPY api/openapi.json ../api/openapi.json

ARG VITE_OIDC_AUTHORITY
ARG VITE_BACKEND_URL

RUN pnpm build

FROM caddy:2.11-alpine

COPY --from=build /app/web/dist /srv
