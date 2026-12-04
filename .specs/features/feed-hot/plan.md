# Ordenação hot

**Approved**: 2026-12-04 - user: "Confirmo as duas premissas, pode implementar"
**Settled mid-build:** none
**Review:** sent at c657a75
**Fix pass:** done - testes de `FeedHotTest` passam a falhar se o empate entre -1, 0 e 1, a fórmula do `hot_rank` (T e data fixa), os filtros nas páginas seguintes ou o prefixo `hot:` mudarem; nada muda no código de produção; o keyset com `OR` (achado 5) fica como no `top`

## Problem

O feed de uma categoria só ordena por data (`new`) ou por score dentro de uma janela (`top`). Nada combina os dois: um post novo e bem votado não se destaca no `new`, e no `top` um post antigo muito votado segura o primeiro lugar até sair da janela. `sort=hot` é aceito e responde 501 `not_implemented`. O pedido não traz evidência de uso; o `ROADMAP.md` havia adiado o item até haver dados reais.

Quando isto for entregue, quem lê uma categoria com `sort=hot` vê primeiro os posts bem votados e recentes.

## Shape

Reusa o feed existente (`PostService.feed`, o keyset de `top`, `FeedCursor`, o carregamento em lote de autores e votos) e substitui o stub `findHot`. A ordenação roda no Postgres (coluna gerada, índice e query do repositório), coberta por testes de integração com Testcontainers; o cursor fica em `FeedCursor`.

1. `GET /api/v1/categories/{categoryId}/posts?sort=hot` -> `content.post` (exists) - valida `limit`, `period`, categoria e cursor
2. `content.post` (exists) - lê `Post` por `(hot_rank, id)` decrescente (door 1), a partir do cursor (door 2)
3. `profile` (exists) - devolve os autores em lote
4. out: `FeedPage` com `items` e `nextCursor`
5. `PUT`/`DELETE` de voto -> `content.post` (exists) - o `UPDATE` de `score` já existente faz o Postgres recalcular `hot_rank` (door 1)

```mermaid
sequenceDiagram
    participant C as Cliente
    participant P as content.post
    participant D as Postgres
    participant R as profile
    C->>P: 1. GET feed sort=hot
    P->>D: 2. posts por (hot_rank, id)
    P->>R: 3. autores em lote
    P-->>C: 4. FeedPage
    C->>P: 5. voto
    P->>D: 5. score + delta (hot_rank recalculado)
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `sort=hot` era um valor aceito que respondia 501, agora ordena o feed - quem ramifica: `PostService.feed` e `nextCursor` |
| stored data | coluna gerada `post.hot_rank`; o Postgres preenche as linhas existentes na migration, sem backfill próprio |
| readers | só o feed `hot`; `PostResponse`, `PostSummary` e a busca não expõem `hot_rank` |

```mermaid
erDiagram
    CATEGORY ||--o{ POST : "contém"
```

New: coluna gerada `post.hot_rank` e índice `post_category_hot_idx`. One-way constraints: `hot_rank` calculado só pelo banco (door 1).

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/categories/{categoryId}/posts` | `sort=hot`, `period`, `cursor`, `limit` | `items`, `nextCursor` | `200`, `400`, `401`, `404`; o `501` deixa de existir | usuário autenticado; sem token, 401 |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. rank persistido (V27) | `hot_rank float8 GENERATED ALWAYS AS (sign(score) * log(greatest(abs(score), 1)::float8) + extract(epoch FROM created_at - TIMESTAMPTZ '2026-01-01 00:00:00+00')::float8 / 86400) STORED`; índice `post_category_hot_idx ON post (category_id, hot_rank DESC, id DESC)` | decaimento sobre `now()` (estilo Hacker News): não pode ser gravado nem indexado, e o cursor teria de congelar o horário |
| 2. cursor do `hot` | base64url sem padding de `hot:<rank>:<uuid>` | `<rank>:<uuid>` sem prefixo: um cursor de `top` (`score:id`) seria aceito como cursor de `hot` e devolveria uma página errada em vez de 400 |

- Nothing else in this change is hard to reverse

## Criteria

### S1: o feed hot ordena por votos e idade (P1)

A primeira página de `sort=hot` mostra os posts na ordem do `hot_rank`.

**Acceptance Criteria**

1. WHEN um usuário autenticado pede `sort=hot` THEN the system SHALL responder 200 com os posts da categoria em ordem decrescente de `sinal(score) * log10(max(|score|, 1)) + segundos desde 2026-01-01T00:00:00Z / 86400`
   - mesma idade: score 100 antes de 10, antes de 0; um dia mais velho com score 100 antes do novo com score 1; um dia mais velho com score 5 depois do novo com score 1; dois dias mais velho com score 50 depois do novo com score 0
2. WHEN dois posts têm a mesma idade e score negativo THEN the system SHALL colocar o de score menor depois
   - score -10 depois de score 0; score -1, 0 e 1 têm o mesmo rank
3. WHEN dois posts têm o mesmo `hot_rank` THEN the system SHALL colocar primeiro o de `id` maior
4. WHEN o score de um post muda por voto THEN the system SHALL usar o novo score na leitura seguinte do feed `hot`
5. WHEN `period` é `day`, `week`, `month` ou `all` com `sort=hot` THEN the system SHALL devolver a mesma lista, inclusive posts anteriores à janela
   - post de 40 dias aparece com `period=day`
6. IF `period` ou `limit` é inválido com `sort=hot` THEN the system SHALL responder 400 `validation_failed`
7. The system SHALL incluir no feed `hot` só posts `ACTIVE` da categoria pedida

### S2: o feed hot pagina por cursor (P1)

As páginas seguintes continuam de onde a anterior parou.

**Acceptance Criteria**

8. WHEN há mais posts que `limit` THEN the system SHALL devolver um `nextCursor` que traz a página seguinte sem repetir nem pular posts, enquanto nenhum voto mudar
   - 45 posts com `limit=20` dão páginas de 20, 20 e 5; empate de `hot_rank` na fronteira de duas páginas
9. WHEN não há mais posts THEN the system SHALL devolver `nextCursor` nulo, e uma categoria sem posts devolve `items` vazio
10. IF o cursor não é um cursor de `hot` THEN the system SHALL responder 400 `invalid_cursor`
    - cursor de `new`; cursor de `top`; texto qualquer
11. IF um cursor de `hot` é usado com `sort=new` ou `sort=top` THEN the system SHALL responder 400 `invalid_cursor`
12. The system SHALL ler uma página do feed `hot` com o mesmo número de comandos SQL para 1 e para 20 posts

## Out of scope

| Excluded | Why |
| --- | --- |
| comentários no rank | decisão do usuário: só votos nesta versão |
| `T` configurável | está dentro da coluna gerada; mudar exige migration |
| ordenação `hot` em comentários ou na busca | o pedido é o feed |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| peso do tempo | `T` = 86400 s (1 dia) | usuário: "ok nas recomendações" | y |
| `period` no `hot` | validado e sem efeito | usuário: "ok nas recomendações" | y |
| score negativo | afunda o post | usuário: "ok nas recomendações" | y |
| comentários | não contam | usuário: "ok nas recomendações" | y |
| voto entre duas páginas | um post pode repetir ou sumir, como no `top` (AD-020) | usuário: "Confirmo as duas premissas, pode implementar" | y |
| adiamento do `ROADMAP.md` | o item sai de `Adiado`, e uma decisão nova em `.specs/STATE.md` registra a fórmula e o cursor, atualizando a AD-034 | usuário: "Confirmo as duas premissas, pode implementar" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/feed-hot/request.md` - binding - o pedido
