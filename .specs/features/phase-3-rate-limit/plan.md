# Phase 3 - Rate limit por usuário e ação

**Approved**: 2026-12-02 - user: "aprovado"
**Settled mid-build:** none
**Review:** sent at 094f2e8 (base 25ba11f)
**Fix pass:** done - added `RateLimitConfigTest` so a broken binding of `application.yaml` (refill periods included) fails; no other change. Not changed: the `@Scheduled` wiring of `evictIdle` is not tested (the method is, criterion 18); two `KeycloakLoginTest` failures in the reviewer's copy were the Keycloak container exiting on that machine, the full build passes here

## Problem

Hoje um estudante autenticado pode criar posts, comentários, votos e denúncias sem limite: um script ou uma conta com mau comportamento enche categorias e a fila de moderação em segundos, e moderadores pagam o custo de limpar. O banimento (Fase 1) age depois do dano e só com um moderador presente. A fonte é o `ROADMAP.md` (Fase 3, item "Rate limit e anti-spam") e `request.md`; não há capturas. A pesquisa web da sessão (Bucket4j por `sub`, `Retry-After` em segundos, starter sem suporte ao Spring Boot 4 listado) está em `request.md`.

Quando isto for entregue: quem passa do limite numa ação recebe 429 com `Retry-After` e `code` `rate_limited` e tenta de novo depois; o uso normal não é afetado e moderador e admin não são limitados.

## Shape

Reutiliza o filtro de segurança do `WriteGateFilter` (AD-010) como ponto de entrada, o `ProblemWriter` para o corpo RFC 9457, o `Clock` injetável (AD-022) como referência de tempo e o `ProblemWriter.CODES`. As regras que mudam resultado (qual rota conta, qual ação, capacidade e reposição, isenção de staff, segundos do `Retry-After`) são funções e um objeto puros em `shared.ratelimit`, testados sem Spring; o filtro e a ordem de precedência são testados com MockMvc e Postgres real, e o tempo usa um `TimeMeter` falso, nunca `sleep`.

1. escrita em `/api/v1/**` -> `WriteGateFilter` (exists) - `user_banned` continua primeiro e entrega ao próximo filtro
2. `RateLimitFilter` (door 1) - se a requisição é uma das seis rotas contadas e quem chama não é staff, resolve a ação (`POST`, `COMMENT`, `VOTE`, `REPORT`) e gasta uma ficha do bucket de `(sub, ação)`
3. `RateLimiter` (door 1) - mapa em memória `(sub, ação)` -> bucket Bucket4j, criado na primeira vez, que devolve "aceito" ou "recusado, espere N segundos"
4. out: aceito segue para a autorização e o controller (exists); recusado devolve 429 `rate_limited` com `Retry-After`, sem chegar ao controller

```mermaid
sequenceDiagram
    participant C as Cliente
    participant W as WriteGateFilter (exists)
    participant F as RateLimitFilter (door 1)
    participant L as RateLimiter (door 1)
    participant K as Controller (exists)
    C->>W: 1. POST/PUT numa rota de escrita
    W->>F: user_banned ja resolvido
    F->>L: 2. tryConsume(sub, acao)
    L-->>F: 3. aceito, ou espere N s
    F->>K: 4. aceito segue
    F-->>C: 4. 429 rate_limited + Retry-After
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nenhum termo existente muda de sentido; "ação limitada" é novo e só `RateLimitFilter` ramifica nele |
| stored data | nothing to migrate: contadores em memória (AD-033) |
| readers | `openapi.json` ganha a resposta 429 nas seis operações; clientes (a SPA da Fase 4) leem `Retry-After` |

```mermaid
erDiagram
    UserProfile ||--o{ Bucket : "sub, acao (memoria, nao persiste)"
```

New: nothing stored; um mapa em memória indexado por `(sub, ação)`. One-way constraints: nenhuma no banco.

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `POST /api/v1/categories/{categoryId}/posts` | as da rota atual | as da rota atual | as atuais, `401` sem token, `429` `rate_limited` com `Retry-After` | usuário autenticado; sem token recebe 401; staff não é limitado |
| `POST /api/v1/posts/{postId}/comments` | idem | idem | as atuais, `401` sem token, `429` | usuário autenticado; sem token recebe 401; staff não é limitado |
| `PUT /api/v1/posts/{id}/vote` | idem | idem | as atuais, `401` sem token, `429` | usuário autenticado; sem token recebe 401; staff não é limitado |
| `PUT /api/v1/comments/{id}/vote` | idem | idem | as atuais, `401` sem token, `429` | usuário autenticado; sem token recebe 401; staff não é limitado |
| `POST /api/v1/posts/{id}/reports` | idem | idem | as atuais, `401` sem token, `429` | usuário autenticado; sem token recebe 401; staff não é limitado |
| `POST /api/v1/comments/{id}/reports` | idem | idem | as atuais, `401` sem token, `429` | usuário autenticado; sem token recebe 401; staff não é limitado |

Resposta 429: `Content-Type: application/problem+json`, cabeçalho `Retry-After: <segundos inteiros, arredondado para cima, mínimo 1>`, corpo `ProblemDetail` com `status 429` e `code "rate_limited"`.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| Dependência `com.bucket4j:bucket4j_jdk17-core` (8.23.0, a mais recente no Maven Central; a busca web apontava 8.14.0, defasada) em `build.gradle.kts`, usada sem o starter | `Bucket.builder().addLimit(Bandwidth.builder().capacity(n).refillIntervally(1, period).build()).withCustomTimePrecision(meter).build()` | `bucket4j-spring-boot-starter`: a tabela de compatibilidade lista no máximo Spring Boot 3.2; escrever o mapa à mão: reimplementa token bucket e perde o `TimeMeter` testável |
| Contrato da recusa: `429`, `Retry-After` (segundos, ceil, mínimo 1), `code` `rate_limited` em `ProblemWriter.CODES` | `{"status":429,"title":"Too Many Requests","detail":"...","code":"rate_limited"}` | `X-Rate-Limit-Retry-After-Seconds` (nome não padrão, cliente não o reconhece); 403 (confunde com papel) |
| Contadores em memória por instância (AD novo) | `ConcurrentHashMap<RateKey(sub, action), Bucket>` com `RateKey` um data class | PostgreSQL e Redis: o usuário escolheu memória; com N réplicas o limite efetivo é N vezes maior e a Fase 4 reavalia |
| Configuração `forum.rate-limit.<acao>.capacity` e `.refill-period` em `application.yaml` | `forum.rate-limit.post.capacity: 3` / `forum.rate-limit.post.refill-period: PT5M` | constantes no código: trocar valor exigiria build |

- Nothing else in this change is hard to reverse

## Criteria

### S1: Criar post respeita o limite (P1)

Um estudante que cria posts além do limite recebe 429 com `Retry-After`; o contrato da recusa e a configuração nascem aqui.

**Acceptance Criteria**

1. WHEN uma STUDENT cria posts numa categoria a que tem acesso THEN the system SHALL aceitar os 3 primeiros (201) e recusar o 4º com 429 `rate_limited`
   - 3 posts em sequência → 201, 201, 201; o 4º → 429; outro estudante no mesmo instante → 201
2. WHEN a API recusa por limite THEN the system SHALL enviar `Retry-After` com os segundos até a próxima ficha, inteiros, arredondados para cima, mínimo 1
   - falta 4 min 30 s → `270`; falta 200 ms → `1`; exatamente 300 s → `300`
3. WHEN passa o período de reposição (5 min no relógio de teste) THEN the system SHALL voltar a aceitar um post
   - 4 min 59 s após o 4º → 429; 5 min → 201
4. IF o limite recusa uma criação THEN the system SHALL NOT executar o controller
   - a recusa não cria post; a contagem de posts da categoria não muda
5. WHEN o limite de posts de um usuário se esgota THEN the system SHALL NOT afetar os buckets de comentário, voto e denúncia do mesmo usuário
6. IF uma criação é recusada por validação, categoria inexistente ou restrição de curso THEN the system SHALL ter gasto uma ficha da mesma forma
   - 3 tentativas com título vazio (400) + 1 válida → 429 na válida
7. The system SHALL ler capacidade e reposição de `forum.rate-limit.post.*` e usar os valores do usuário, sem constante no código
   - `capacity: 1` na configuração de teste → o 2º post é recusado

### S2: Comentar, votar e denunciar (P1)

As outras três ações passam a contar, com os mesmos contrato e precedência.

**Acceptance Criteria**

8. WHEN uma STUDENT comenta THEN the system SHALL aceitar 10 e recusar o 11º com 429 `rate_limited`; a reposição é 1 ficha a cada 30 s
   - 10 comentários → 201; o 11º → 429; após 30 s → 201
9. WHEN uma STUDENT vota (`PUT`) em post ou comentário THEN the system SHALL contar os dois alvos no mesmo bucket `VOTE`: 60 aceitos, o 61º recusado; reposição 1 por segundo
   - 30 votos em post + 30 em comentário → aceitos; o 61º em qualquer alvo → 429
10. WHEN uma STUDENT denuncia post ou comentário THEN the system SHALL contar os dois no mesmo bucket `REPORT`: 5 aceitos, o 6º recusado; reposição 1 a cada 2 min
11. IF um voto é removido (`DELETE`), um post ou comentário é editado ou apagado, ou uma rota de moderação ou admin é usada THEN the system SHALL NOT gastar ficha
    - 100 `DELETE /vote` seguidos → todos aceitos; o bucket `VOTE` continua cheio
12. IF uma denúncia repetida (409 `already_reported`) ou de conteúdo próprio (403/409 do domínio) é enviada THEN the system SHALL tê-la contado, igual a qualquer tentativa
13. The system SHALL listar as seis rotas contadas num único lugar, e um teste SHALL enumerar os mapeamentos não-GET e falhar para qualquer rota fora da lista de contadas e da lista explícita de livres
    - nova rota `POST /api/v1/foo` sem classificação → o teste falha

### S3: Staff, precedência e memória (P1)

Moderador e admin passam, os erros de identidade vêm antes do limite e os buckets não crescem sem fim.

**Acceptance Criteria**

14. WHEN um MODERATOR ou ADMIN usa as seis rotas THEN the system SHALL NOT limitar e NOT criar bucket
    - 20 posts do MODERATOR → 201 todos; `activeBuckets()` continua 0
15. IF a requisição não tem token válido THEN the system SHALL responder 401 `unauthenticated` e NOT gastar ficha
16. IF quem chama está banido THEN the system SHALL responder 403 `user_banned` antes do limite e NOT gastar ficha
    - banido com bucket vazio → 403 `user_banned`, não 429
17. IF quem chama já esgotou o bucket e envia corpo inválido THEN the system SHALL responder 429 antes de qualquer validação do controller
18. WHEN um bucket volta a ficar cheio e fica ocioso THEN the system SHALL descartá-lo do mapa
    - após reposição completa mais uma limpeza → `activeBuckets()` volta a 0; um bucket parcialmente cheio permanece
19. WHEN duas requisições simultâneas do mesmo usuário disputam a última ficha THEN the system SHALL aceitar exatamente uma
    - bucket com 1 ficha, 2 threads com barreira → um 2xx e um 429
20. The system SHALL declarar `429` com `code` `rate_limited` e o cabeçalho `Retry-After` nas seis operações de `openapi.json`, e `rate_limited` em `ProblemWriter.CODES`
    - `./gradlew updateOpenApi` regenerado e commitado; o teste de spec falha se estiver defasado

## Out of scope

| Excluded | Why |
| --- | --- |
| Rate limit por IP, TLS e proxy | ROADMAP: fica no Caddy, Fase 4 |
| Conteúdo duplicado, contas novas com limite menor, CAPTCHA | usuário limitou o escopo ao rate limit por usuário e ação (round 1) |
| Limite em leituras, busca e feed | usuário limitou a ações que criam conteúdo ou sinal (round 1) |
| Contadores compartilhados entre réplicas (Redis, JDBC) | usuário escolheu memória por instância (round 1); reavaliar na Fase 4 |
| Cabeçalhos informativos `RateLimit-*` em respostas 2xx | não pedido; contrato mínimo é `Retry-After` na recusa |
| Limite próprio mais folgado para staff | usuário escolheu isenção (round 1) |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Quais ações contam | criar post, comentar, votar (`PUT`), denunciar | round 1, escolha do usuário | y |
| Staff | isento | round 1, escolha do usuário | y |
| Armazenamento | memória por instância | round 1, escolha do usuário | y |
| Valores | post 3 +1/5 min; comentário 10 +1/30 s; voto 60 +1/s; denúncia 5 +1/2 min | round 2, escolha do usuário | y |
| Tentativa rejeitada pelo domínio | gasta ficha | round 2, escolha do usuário | y |
| Voto em post e em comentário dividem o bucket `VOTE`; denúncia de post e de comentário dividem `REPORT` | um bucket por ação, não por alvo | o ROADMAP lista "votos, denúncias" como ações, não alvos | n |
| Ordem das checagens | 401, depois `user_banned`, depois 429, depois papel e validação | `user_banned` já vem antes de tudo (AD-010); limite antes do controller evita custo | n |
| `Retry-After` | segundos inteiros, arredondado para cima, mínimo 1 | RFC 9110 aceita segundos inteiros; a pesquisa mostrou a prática | n |
| Descarte de buckets | quando ficam cheios e ociosos | evita crescer um item por usuário para sempre | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source (não há fonte binding além do `ROADMAP.md`)

## Sources

- `ROADMAP.md` Fase 3, item "Rate limit e anti-spam" - binding - ações, `Retry-After`, `code` estável, limite por IP fora
- `request.md` - binding - respostas das rodadas 1 e 2
- Pesquisa web da sessão (Baeldung/OneUptime sobre Bucket4j, starter sem Boot 4) - non-binding - informa a escolha da biblioteca e do cabeçalho
