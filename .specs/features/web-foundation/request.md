# Pedido: web-foundation

## Mensagens do usuário, na ordem (2026-12-07)

1. "como está o plano para o frontend?
Penso em pnpm, React 19, Tanstack Query, React Router v8 Data Mode, Kubb para gerar automaticamente os hooks do Tanstack Router, Vite, Vitest, Nuqs para Query Parameters, React Hook Form, e alguma lib de markdown"
2. "1 - já confirmei e está ok, puxe a documentação mais recente
2 - sim, digitei errado. Tanstack Query
3 - mostre a diferença, vantagens e desvantagens, tamanho etc
4 - ok"
3. "vou usar o valibot também ao invés do zod"
4. "qual o tamanho do zod/mini"
5. "plugin-zod com zod/mini, e sobre ferramentas de lint e format"
6. "lib oidc: react-oidc-context
lint e format: biome
vou usar shadcn com tailwindcss também"

## A que respondem as mensagens 2 a 6

O agente respondeu à mensagem 1 que não havia plano para o frontend (sem `packages/web`, sem `web-foundation`) e levantou
quatro pontos: (1) confirmar o React Router v8; (2) o Kubb gera hooks do TanStack **Query**, não do Router; (3) escolher
a lib OIDC; (4) a lib de Markdown (`react-markdown` com `remark-gfm`, sem HTML nem imagem, esquemas só `http`, `https`,
`mailto`). Propôs abrir a feature `web-foundation` (esqueleto: pnpm, Vite, Vitest, Kubb gerando de `openapi.json`, login
PKCE e `/me`), com as telas em planos seguintes.

Medido ou lido na conversa:

- React Router 8.5.3: React >= 19.2.7, Node >= 22.22; `createBrowserRouter` de `react-router`, `RouterProvider` de
  `react-router/dom`; nuqs 2.10.3 aceita `react-router ^8`.
- Kubb 5: `@kubb/plugin-react-query` 5.14.9, `@kubb/plugin-zod` 5.13.11 com a opção `mini: true`.
- Zod/mini 5,2 KB gzip, valibot 1,4 KB gzip (um schema pequeno); o usuário escolheu `plugin-zod` com `zod/mini`.
- OIDC: `react-oidc-context` 3.3.1 sobre `oidc-client-ts` 3.5.0 (~20 KB gzip) escolhido contra `keycloak-js`.
- Biome 2.6.10 escolhido para lint e format (sem o plugin do TanStack Query).
- O usuário anexou ao pedido o artefato "Fórum universitário — protótipo de design" (claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA).
