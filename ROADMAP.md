# ROADMAP — Fórum universitário

API (Spring Boot + Kotlin, Resource Server) + Keycloak (OIDC) + SPA React/Vite, em monorepo (`packages/api`, `packages/web`).
Cada fase vira uma feature com plano próprio em `.specs/features/<fase>/` (fluxo `tlc-spec-lean`). Fatias são **verticais**: rota, regra, testes e (quando houver) tela.

## Decisões de base

| Tema | Decisão |
| --- | --- |
| Usuários | Restritos ao domínio de e-mail institucional; cadastro no Keycloak com verificação de e-mail. Federação com o SSO da universidade fica para depois. |
| Autorização | **RBAC na borda** (`STUDENT`, `MODERATOR`, `ADMIN`, vindos do JWT) + **ABAC no domínio** (autoria, usuário banido). Uma `Policy` pura e testável por fatia. |
| Usuário na API | Tabela `user_profile` com o `sub` do JWT como chave, criada no primeiro acesso. Apelido público no fórum; e-mail e dados pessoais ficam só no Keycloak. |
| Conteúdo | Categorias criadas pelo admin (vínculo opcional com curso/disciplina). Posts em texto (Markdown, AD-039) com anexos à parte. Comentários em árvore com profundidade limitada. Voto positivo e negativo. Edição e soft-delete pelo autor. |
| Stack | Spring MVC (servlet; devolve JSON para a SPA) + Spring Data JPA, Gradle Kotlin DSL, PostgreSQL + Flyway. |
| Código | Pacote por fatia (`content`, `moderation`, `notification`...), cada uma com `http`, `core` e `persistence` (AD-111), sem arquitetura hexagonal completa. |
| Contrato | OpenAPI code-first com springdoc, visualizador Scalar (confirmar módulo/versão na Fase 0). Spec gerado é commitado e checado no CI. Erros em RFC 9457 (`ProblemDetail`) com `code` estável. IDs públicos UUID v7. |
| Testes | Unitários em policies e regras; integração com Testcontainers (Postgres real); segurança com `jwt()` do `spring-security-test`; um e2e de login contra Keycloak em container. |

## Fase 0 — Fundação

Fatias:
- **F0-S1** Esqueleto do monorepo + API Spring Boot/Kotlin (Gradle KTS) com `GET /health` público, rodando e testado.
- **F0-S2** `docker-compose` com Postgres e Keycloak (realm importado: clients `forum-api` e `forum-web` público com PKCE, papéis, domínio de e-mail institucional).
- **F0-S3** Resource Server: validação do JWT por `issuer-uri`, conversão de `realm_access.roles` em autoridades, rota protegida de exemplo; 401/403 em `ProblemDetail`.
- **F0-S4** Flyway + Testcontainers + primeira migration; `user_profile` criado no primeiro acesso autenticado.
- **F0-S5** springdoc + Scalar com "Try it" via OAuth2 PKCE no Keycloak; spec commitado.
- **F0-S6** CI (GitHub Actions): build, testes, ktlint/detekt, checagem do spec OpenAPI.
- Atualizar `AGENTS.md` com comandos reais de build/teste/lint e como subir o Keycloak.

**Pronto quando:** `docker compose up` + API local permitem logar no Scalar e chamar uma rota protegida; CI verde; 401 sem token e 403 com papel errado cobertos por teste.

## Fase 1 — MVP

Fatias:
- **F1-S1** Perfil: `GET/PATCH /me` (apelido público, único).
- **F1-S2** Categorias: admin cria/edita; qualquer usuário lista.
- **F1-S3** Posts: criar, ver, editar (autor), soft-delete (autor).
- **F1-S4** Feed por categoria: ordenações `new` e `top` (por período), paginação por cursor.
- **F1-S5** Comentários em árvore com limite de profundidade; editar e soft-delete pelo autor sem quebrar a árvore.
- **F1-S6** Votos: positivo/negativo, um por usuário por alvo, trocar e remover voto; score consistente (contagem e ordenação dentro da camada testada).
- **F1-S7** Moderação direta: moderador/admin remove post ou comentário; banir/desbanir usuário (ABAC: banido não escreve nem vota).

**Pronto quando:** todas as rotas têm critérios EARS com teste que falha se a regra estiver errada; policies de autoria e banimento com testes unitários; erros com `code` estável documentados no OpenAPI; ninguém edita conteúdo alheio nem vota duas vezes.

## Fase 2 — Moderação e descoberta

- Busca de posts com full-text do PostgreSQL (`tsvector`), sem Elasticsearch.
- Denúncias por usuários e fila de moderação.
- Restrição de categorias por curso (atributo vindo do Keycloak ou de `user_profile`).
- Janela de edição (ex.: autor edita até N minutos depois de postar).

**Pronto quando:** denúncia gera item na fila com ciclo aberto → resolvido; busca respeita remoções e banimentos; restrição por curso coberta por policy e teste.

## Fase 3 — Qualidade do feed e proteção

- Rate limit e anti-spam na API: limites por usuário (`sub` do JWT) e por ação (posts, comentários, votos, denúncias), resposta 429 com `Retry-After` e `code` estável. O limite por IP fica no Caddy (Fase 4).
- Notificações (respostas e menções).
- Imagens, vídeos e anexos em armazenamento de objetos compatível com S3: **RustFS** no `docker-compose` e nos testes (Testcontainers) como simulador; S3 real em produção. O corpo em Markdown não aceita imagens nem HTML (AD-039): mídia entra só como anexo próprio. Cliente AWS SDK v2 com `endpointOverride` e path-style. Validar no RustFS: presigned URL (PUT/GET), multipart e CORS; plano B: Garage ou SeaweedFS (só trocar a imagem). Definir no plano se o upload é direto do cliente (presigned) ou via API.
- LGPD: exportação e exclusão de conta e dados (plano `lgpd`). Exportação em JSON na hora; exclusão com 7 dias para cancelar, que mantém a árvore de conteúdo sob o autor "usuário removido", é concluída no Keycloak à mão por um `ADMIN`, que confirma na API (AD-062), e guarda por 90 dias o que a moderação removeu (AD-053 a AD-055).

**Pronto quando:** cada item tem plano próprio aprovado; LGPD preserva a árvore de comentários (anonimização) e remove dados pessoais do Keycloak e da API.

## Adiado

- Defesa de quem recebe notificações: silenciar ou bloquear um usuário, preferências por tipo de aviso e decidir se o aviso de conteúdo apagado ou removido continua na contagem de não lidas (hoje continua). Sem isso, a mesma pessoa pode ser mencionada repetidamente, limitada apenas pelo teto de 10 menções por post ou comentário e pelo rate limit de criação.
- LGPD: aviso por e-mail do pedido e da exclusão, e exclusão da conta de outra pessoa por um admin: fora da primeira versão.
- Perfil (plano `profile`): denunciar ou remover o perfil, a bio ou a foto de alguém não existe; a moderação só alcança posts e comentários. Risco aceito (AD-099): uma foto ou bio abusiva só some quando o dono troca, ou com banimento e remoção da conta.
- Sistema de e-mails (ideia para o futuro, sem plano): permitiria avisar o admin das exclusões que esperam no Keycloak, além do usuário.

## Fase 4 — Front e entrega

- `packages/web` (React + Vite), Authorization Code + PKCE contra o Keycloak, sem segredo no cliente. **Feito** (plano `web-foundation`): esqueleto com login, `getMe`, shell com tema claro e escuro, páginas 404/403, renderizador de Markdown seguro, tema de login do Keycloak e job de CI. As telas de feed, post e demais seguem em planos próprios, cada um ligado à sua tela do protótipo (AD-068).
- Telas para feed, post, comentários, votos, moderação (estados vazio, carregando, erro e não autorizado).
- Telas que faltam no front, cada uma com plano próprio ligado à sua tela do protótipo (AD-068): notificações (lista paginada e contagem de não lidas); editar perfil (`PATCH /me`, feito no plano `profile`: foto, `about` e `bio`, perfil público em `/users/:id`; os cartões "Seus dados" e "Excluir conta" do protótipo entraram no plano `web-lgpd`); administração (feita no plano `web-admin`: criar e editar categorias e cursos e confirmar as exclusões de conta que esperam no Keycloak; só `ADMIN`, com o estado de não autorizado); LGPD (abaixo); anexos (abaixo).
- Anexos: o front remove os metadados (EXIF, localização GPS) de imagens antes do upload e avisa que vídeos e PDFs são publicados como enviados; a API não limpa metadados (plano `attachments`).
- Corpo de posts e comentários em Markdown (AD-039): o front não renderiza HTML nem imagem, e exibe links como links, sem player, miniatura ou prévia de conteúdo externo.
- Proxy reverso **Caddy** na frente de tudo (`packages/infra/caddy/Caddyfile`): `reverse_proxy` para a API (`/api`, `/docs`), para o Keycloak (host próprio) e arquivos estáticos da SPA com fallback para `index.html`; **TLS** automático (Let's Encrypt) com redirecionamento de HTTP para HTTPS; **rate limit por IP** (plugin `mholt/caddy-ratelimit`, imagem do Caddy construída com `xcaddy`): limite folgado em `/api` (rede universitária com NAT) e limite baixo no endpoint de token do Keycloak. A API passa a confiar nos cabeçalhos do proxy (`server.forward-headers-strategy=framework`) e o Keycloak é configurado para proxy (`KC_PROXY_HEADERS=xforwarded`, `KC_HOSTNAME`, `KC_HTTP_ENABLED=true`); só o Caddy expõe portas. Se o provedor escolhido oferecer balanceador com TLS gerenciado, o plano decide se o Caddy ainda é necessário.
- LGPD no front: telas de exportação, pedido e cancelamento da exclusão em `/profile` e a tela de conta excluída. **Feito** (plano `web-lgpd`; a confirmação pelo admin foi feita no plano `web-admin`).
- LGPD no deploy: definir a retenção de logs e backups; alertar sobre o aviso horário de exclusões que esperam no Keycloak; o endereço do console devolvido pela API supõe o console na mesma URL base do issuer.
- Imagem Docker da API e deploy (provedor ainda não escolhido; decidir no início da fase).

**Pronto quando:** um estudante se cadastra, loga, posta, comenta e vota pela SPA; moderador remove conteúdo; deploy reproduzível a partir do CI.

## Fora do escopo por enquanto

Subfóruns criados por usuários, federação com o SSO da universidade, Elasticsearch, arquitetura hexagonal completa, WebFlux.

## Riscos e pontos a confirmar

- Nome e versão do módulo Scalar do springdoc (Fase 0); plano B: página estática apontando para `/v3/api-docs`.
- Profundidade máxima de comentários e janela do `top` (hoje/semana/mês/sempre): valores definidos no plano da Fase 1.
- Compatibilidade do RustFS com S3 (presigned, multipart, CORS): verificada no spike do plano `attachments` (`.specs/features/attachments/spike-rustfs.md`); repetir as verificações no S3 real antes de produção.
- Atributo de curso: claim do Keycloak ou tabela da API (decidido na Fase 2: tabela da API).
- Rate limit no Caddy exige plugin de terceiros e uma imagem construída com `xcaddy` (o Caddy oficial não traz); confirmar a sintaxe e a versão do `caddy-ratelimit` no início da Fase 4. Plano B: nginx com `limit_req`, que é embutido.
- LGPD: o projeto é pessoal por enquanto. Antes de abri-lo a outras pessoas, rever a retenção de dados identificados depois de um pedido de exclusão (AD-053; `.specs/features/lgpd/research.md`) e tratar os deveres de quem opera o fórum: encarregado, registro das operações, base legal e menores.
- LGPD: um usuário apagado no console do Keycloak sem pedido na API não é percebido por ela, que mantém os dados dele; a exclusão começa sempre por um pedido na API.
