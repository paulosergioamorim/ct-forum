# Plano: loaders no React Router, sem lazy loading (packages/web)

## Context

Hoje cada página é `lazy: () => import(...)` e busca seus dados dentro do componente (`useQuery`). O usuário clica, espera o chunk, vê a página montar e só então vê "Carregando…" enquanto a API responde (cascata chunk -> render -> query). Não há feedback no clique nem `errorElement`.

Objetivo: o router busca o chunk **e** os dados antes de trocar de página. A página renderiza já com o dado no cache do TanStack Query. Pedido do usuário: remover o lazy loading (páginas e `Forbidden`) e implementar os loaders, com barra de navegação pendente e `errorElement`.

Custo aceito: sem `lazy`, o bundle principal cresce de ~217 kB gzip para ~330 kB (as páginas somam ~35 kB; `Markdown` 50 kB; `formMessages` 13 kB; `layout-fetched` 12 kB; o resto são módulos compartilhados). Medido no build de teste.

## Decisões

- **Loaders usam o cache, não o `useLoaderData`.** O loader chama `queryClient.ensureQueryData({ ...options, revalidateIfStale: true })`. A página continua com os mesmos hooks (`useGetPost`, `useFeed`...), então os componentes quase não mudam. Há cache: a navegação volta na hora e atualiza em segundo plano. Sem cache: espera a rede.
- **O loader nunca lança.** Um `.catch` devolve `null`, porque 404/403/400 já são tratados pela página (`NotFound`, `QueryState`). O comentário no código diz o porquê.
- **Só espera o necessário para a primeira tela.** O resto dispara com `void` e não bloqueia.
- **Sem sessão, o loader não faz nada.** Os loaders rodam antes de o `RequireLogin` renderizar. Na volta do Keycloak (`/?code=...`) e com o visitante deslogado não há token: a chamada daria 401 e o `restartLogin` do `client.ts` dispararia, em disputa com o `signinRedirect` do `RequireLogin`. Por isso o loader consulta `userManager.getUser()` antes e sai sem pedir nada se for `null`. Nesse caso a página busca sozinha, como hoje.
- **Áreas guardadas** (`/admin`, `/moderation`): o loader espera `getMe` e só busca os dados da área se `canAccess(ROUTE_ROLES[area], me.roles)`. Evita 403 desnecessário para quem vai ver a tela de acesso negado.
- **Sem `useEffect`.** Nada do plano precisa de um.

## Mudanças

### 1. Infraestrutura
- `src/lib/queryClient.ts` (novo): exporta o `queryClient` hoje criado em `src/main.tsx:21` (`retry: false`). `main.tsx` passa a importá-lo.
- `src/lib/preload.ts` (novo): `preload(options)` = `ensureQueryData` + `revalidateIfStale` + `.catch(() => null)`. Reutiliza o `queryClient` acima. Funciona para `queryOptions` e `infiniteQueryOptions` (use `prefetchInfiniteQuery` para as listas, ver 2).
- `src/features/auth/session.ts` + `index.ts`: exporta `signedIn()` = `(await userManager.getUser()) !== null`. `features/auth` já é o dono do `userManager`.
- `src/loaders.ts` (novo, na zona `app` junto de `router.tsx`): um loader por rota, mais o helper `whenSignedIn(load)` que embrulha cada um (`signedIn()` falso -> `return null`). Adicionar `src/loaders.ts` ao padrão da zona `app` em `.fallowrc.json` e a regra de quais `features/*` ela pode importar.

### 2. Expor as opções das queries escritas à mão
Cada hook de lista passa a ter uma função `xxxQueryOptions(...)` (via `infiniteQueryOptions`) que o hook usa, e o feature a exporta no `index.ts`:
- `features/feed/feed.ts` -> `feedQueryOptions({ categoryId, sort })`
- `features/comments/comments.ts` -> `commentsQueryOptions(postId)`
- `features/search/search.ts` -> `searchQueryOptions({ q, categoryId })`
- `features/notifications/notifications.ts` -> `notificationsQueryOptions(tab)`
- `features/moderation/reportQueue.ts` -> `reportQueueQueryOptions(status)`

Os hooks geram a mesma `queryKey` de hoje, para o cache do loader casar com o do componente.

### 3. Loaders por rota (`src/loaders.ts`)
Os `queryOptions` das queries do Kubb já existem (`getPostQueryOptions`, `getMeQueryOptions`, `listCategoriesQueryOptions`, `listCoursesQueryOptions`, `getUserQueryOptions`, `getUnreadNotificationCountQueryOptions`).

| Rota | Espera (bloqueia) | Dispara sem esperar |
|---|---|---|
| `/` | categorias, depois a 1ª página do feed (lê `?cat` e `?sort` de `request.url`, com os parsers de `Feed.tsx`) | `getMe` |
| `/search` | categorias; se `searchStateOf(q)` for uma busca válida, a 1ª página dos resultados | |
| `/new` | categorias, `getMe` | |
| `/notifications` | 1ª página da aba padrão, contagem de não lidas | |
| `/profile` | `getMe`, cursos | |
| `/users/:userId` | `getUser`, cursos | `getMe` |
| `/posts/:postId` | `getPost` | comentários, categorias, `getMe` |
| `/moderation` | `getMe` + (se autorizado) a fila `OPEN` | |
| `/admin*` | `getMe` + (se autorizado) categorias/cursos/exclusões conforme a subpágina | |

O parser da aba padrão (notificações, moderação) e de `cat`/`sort` (feed) é exportado do feature para o loader e a página usarem o mesmo.

### 4. Router sem `lazy` (`src/router.tsx`)
- Imports estáticos de todas as páginas; `lazy: ...` vira `Component: X` mais `loader: ...` de `loaders.ts`.
- Apagar o comentário "Pages are loaded on demand" (linha 8).
- `errorElement` na rota raiz: nova `src/layouts/RouteError.tsx` no estilo de `ProblemScreen`, com o botão "Recarregar" (`window.location.reload()`).
- `HydrateFallback` continua (cobre o carregamento inicial dos loaders).
- `src/features/auth/RoleGuard.tsx`: trocar o `React.lazy` + `Suspense` do `Forbidden` por import estático e remover o `Loading` do `Suspense`.

### 5. Barra de navegação pendente
- `src/layouts/AppShell.tsx`: `useNavigation().state === 'loading'` mostra uma faixa fina no topo (cores do tema, sem literal de cor), com o atraso de 200 ms que o `Loading` já usa (classe `loading-delay` de `index.css`, se servir; senão uma animação com `motion/react` e os tempos de `src/lib/motion.ts`). `aria-busy` no `<main>`.

### 6. Documentação e regras do projeto
- `packages/web/CLAUDE.md`: trocar a regra "Pages are loaded on demand: a route uses `lazy`..." por: páginas são imports estáticos; os dados que a primeira tela precisa são buscados no `loader` da rota (em `src/loaders.ts`), via `preload`, nunca num efeito. Atualizar a linha do `Layout` sobre `pages` ("loaded by `lazy`").
- `.specs/STATE.md`: novo `AD-NNN` ativo que substitui a regra de lazy e registra o motivo (UX: sem cascata chunk -> query; custo: bundle maior). Verificar antes se algum AD ativo menciona "on demand"/lazy de páginas e supersedê-lo.
- Seguir o `tlc-spec-lean`: `request.md` verbatim em `.specs/features/web-route-loaders/`, este plano copiado para `plan.md`, um commit por fatia (infra + auth; hooks de lista; loaders + router; barra + errorElement; docs), e `review.md` ao fim.

## Testes
- `src/router.test.tsx` e `problemPages.test.tsx` seguem passando sem mudança: sem sessão no storage do jsdom, `signedIn()` é falso e os loaders saem sem chamar a API.
- Novos, em `src/loaders.test.ts` (sem navegador, com `fetch` falso como em `client.test.ts`): (a) sem sessão não chama a API; (b) com sessão, a navegação só termina depois da resposta e a query fica no cache; (c) uma resposta 404/500 não faz o loader lançar; (d) usuário sem papel não dispara as chamadas de `/admin`.
- Testes dos hooks refatorados (`search.test.tsx`, `notifications.test.tsx`) continuam valendo; conferir que a `queryKey` não mudou.
- Teste da barra pendente: renderizar o `AppShell` num `createMemoryRouter` com um loader lento e esperar a faixa aparecer e sumir (`waitFor`).

## Verificação
1. `pnpm check` em `packages/web` (generate, `biome ci`, `tsc`, `fallow architecture`, vitest, build).
2. Build: conferir que não restou `import()` de página (`grep -rn "import(" src --include=*.tsx | grep -v test`) e anotar o novo tamanho do bundle principal.
3. Com a stack no ar (compose, API, `pnpm dev`), um subagente novo usa o Playwright MCP (regra do `packages/web/CLAUDE.md`; usuários `student`, `moderator`, `admin`, senha = usuário) para: abrir `/posts/:id` por link direto e por clique e ver que o título e os comentários aparecem sem passar por "Carregando…"; recarregar numa URL profunda logado e deslogado (sem laço de login); voltar do Keycloak (`/?code=`) sem 401; `/admin` como `student` mostra 403 sem chamadas de admin na rede; com a rede estrangulada, a faixa de navegação pendente aparece e a página antiga fica até o dado chegar; um post inexistente mostra `NotFound` e não o `errorElement`; derrubar a API e ver o `errorElement` só em falha inesperada. O relatório vai em `review.md`.

## Riscos
- O comportamento do loader na volta do Keycloak (`?code=`) é a parte mais sensível e não foi exercitado ainda: é o primeiro item do teste com Playwright.
- O bundle principal fica ~50% maior no primeiro acesso. Se incomodar, o `Markdown` (50 kB gzip) é o primeiro candidato a voltar a ser carregado sob demanda, em outro plano.

**Approved**: 2026-12-16 - user: "approved in plan mode (/plan: remova o lazy loading e implemente essa loader function); scope: tudo que a página mostra primeiro; extras: barra pendente, errorElement, Forbidden sem lazy"
