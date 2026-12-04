# Notificação e menção

**Approved**: 2026-12-04 - user: "@.specs/features/notificacao-mencao/ aprovado. implemente"
**Settled mid-build:** 2026-12-04 - sobre edições furarem o limite de menções, usuário: "Teto total, continua". Cada post ou comentário gera no máximo 10 notificações `MENTION`, somando criação e edições (acrescenta um teto aos critérios 20 e 24): `REPLY` não conta, quem já tem aviso do conteúdo não consome vaga, remover uma menção não libera vaga, o excedente fica sem aviso e sem erro; 2026-12-04 - sobre o achado F1 da revisão, usuário: "Mude o F1: a pessoa respondida não conta nas 10 vagas" (a respondida, quando mencionada, não ocupa vaga nos critérios 20 e 21 nem no teto); 2026-12-04 - sobre uma publicação ilegível travar o reenvio, usuário: "implemente A, B e C" (A: o log das esgotadas não lê o evento; B: publicação ilegível vira `ABANDONED` antes do reenvio; C: teste com JSON congelado de cada evento); 2026-12-04 - sobre a edição avisar quem não foi acrescentado, usuário: "implemente só o 4 agora, comparando com o corpo anterior" (nos critérios 24 e 25, só os nicknames que não estavam no corpo anterior são resolvidos; Markdown fica de fora); 2026-12-04 - sobre os riscos 5 (spam por conteúdo novo) e 6 (sem defesa para quem recebe), usuário: "5 mantem atual, adicione 6 no roadmap"
**Review:** sent at a4bd1ec
**Fix pass:** done - F2: a ordem das menções sobrevive ao reenvio (`mentionedSubs` lido como `LinkedHashSet`); F5: o corte do `preview` não parte um emoji; F3 e F4: testes novos (nickname com maiúsculas, statements com origens `POST`). F1 não alterado: o critério 20 só exclui inexistentes e o autor da contagem, decisão levada ao usuário. Depois da passada, F1 foi alterado a pedido do usuário (ver Settled mid-build), sem nova revisão

## Problem

Quem publica um post ou comentário no fórum não fica sabendo que recebeu uma resposta sem voltar e procurar, e não há como chamar outra pessoa para uma conversa: `@nickname` é só texto. Quem paga é o estudante que pergunta e não vê a resposta. O pedido não traz evidência além do ROADMAP, Fase 3: "Notificações (respostas e menções)".

Quando isto for entregue, o usuário vê na API uma lista das respostas e menções que recebeu, sabe quantas ainda não leu e as marca como lidas. Uma falha ao criar o aviso não impede a publicação, e o aviso é criado depois.

## Shape

Reaproveita os serviços públicos de `content` e `profile` para ler autor, estado e trecho em lote, e o padrão de cursor opaco das listas atuais (AD-017, AD-020). As regras que decidem quem é avisado (leitura de `@nickname`, destinatários, limite, duplicidade) rodam em objetos puros (AD-014) cobertos por testes unitários, e o fluxo completo por testes de integração com Testcontainers.

1. `POST` ou `PATCH` de post ou comentário -> `content` (exists) - grava o conteúdo, resolve os `@nickname` em `profile` (exists) e publica o evento por `shared.DomainEvents` (door 1)
2. `shared.DomainEvents` (door 1) - exige transação aberta; o Spring Modulith grava a publicação em `event_publication` (door 2) na mesma transação
3. após o commit, `notification` (door 3) - `@ApplicationModuleListener` decide os destinatários e persiste `Notification` (door 4)
4. job de reenvio em `shared` (exists) - reenvia as publicações que falharam ou travaram (door 2)
5. `GET /api/v1/notifications` -> `notification` (door 3) - lê as notificações do usuário e busca autor, estado e trecho em lote em `content` (exists) e `profile` (exists)

```mermaid
sequenceDiagram
    participant U as Cliente
    participant C as content
    participant S as shared
    participant R as event_publication
    participant N as notification
    U->>C: 1. publica ou edita
    C->>S: 2. DomainEvents.publish
    S->>R: 2. grava a publicação (mesma transação)
    C-->>U: 1. resposta
    R->>N: 3. listener após o commit
    N->>N: 3. grava Notification
    S->>R: 4. reenvia o que falhou ou travou
    U->>N: 5. lista as notificações
    N->>C: 5. estado e trecho em lote
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `@nickname` no corpo de post ou comentário passa a ter efeito; antes era só texto |
| stored data | duas tabelas novas, sem backfill: conteúdo já publicado não gera aviso |
| readers | só as rotas novas de notificação leem os dados novos; o conteúdo existente não muda de formato |
| build | `spring-modulith-core` e o starter do registro passam a ser dependências de execução |

```mermaid
erDiagram
    user_profile ||--o{ notification : "recebe"
    user_profile ||--o{ notification : "provoca"
    post ||--o{ notification : "contexto"
```

New: `notification` e `event_publication` (da biblioteca). One-way constraints: um aviso por destinatário e conteúdo de origem (door 4).

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/notifications` | `cursor`, `limit` | `items[]` (`id`, `type`, `sourceType`, `sourceId`, `postId`, `actor`, `preview`, `status`, `createdAt`, `read`), `nextCursor` | `200`, `400`, `401` | autenticado, só os próprios |
| `GET /api/v1/notifications/unread-count` | - | `count` | `200`, `401` | autenticado, só os próprios |
| `POST /api/v1/notifications/{id}/read` | - | - | `204`, `401`, `403`, `404` | o destinatário; outro usuário recebe `404`, banido `403` |
| `POST /api/v1/notifications/read-all` | - | - | `204`, `401`, `403` | autenticado, só os próprios; banido `403` |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. publicação de eventos | `interface DomainEvent`; `class DomainEvents` (`@Component`) com `@Transactional(propagation = Propagation.MANDATORY) fun publish(event: DomainEvent)` (AD-036) | `ApplicationEventPublisher` direto: publicar fora de transação não falha |
| 2. registro de eventos | `spring-modulith-starter-jdbc`; tabela `event_publication` com o DDL do apêndice 2.2.0 em migration Flyway; `completion-mode=delete`; staleness de 5 minutos; reenvio a cada 1 minuto enquanto `completionAttempts < 10`; sem `abandon-after-attempts` (AD-035) | `@EventListener` síncrono: a falha do aviso derrubaria a publicação. Starter JPA: exige migration compatível com uma entidade da biblioteca, sem DDL no apêndice |
| 3. módulo novo | `br.edu.ctforum.notification` consome eventos de `content`; `content` não depende dele (AD-035) | chamada direta de `content` para `notification`: cria ciclo quando `notification` lê o conteúdo |
| 4. unicidade do aviso | `UNIQUE (recipient_sub, source_type, source_id)` | verificar antes de inserir: reenvio e edição concorrentes duplicam |
| 5. contrato dos eventos | em `content`: `PostPublished`, `PostEdited`, `CommentPublished`, `CommentEdited`, só com ids, `Set<UUID>` de mencionados e `occurredAt`; os de comentário levam `repliedToSub` | levar o texto ou o `@nickname`: copia conteúdo para o registro, e o nickname pode mudar de dono antes do reenvio |

- Nothing else in this change is hard to reverse

## Criteria

### S1: resposta gera notificação (P1)

Quem recebe uma resposta a vê na própria lista.

**Acceptance Criteria**

1. WHEN um usuário comenta um post de outro THEN the system SHALL criar para o autor do post uma notificação `REPLY` com `sourceType` `COMMENT`, o id do comentário e o `postId`
2. WHEN um usuário responde a um comentário de outro THEN the system SHALL criar uma notificação `REPLY` apenas para o autor desse comentário
   - resposta de nível 3 → só o autor do nível 2; autor do post e do nível 1 não recebem
3. IF o destinatário é o próprio autor da ação THEN the system SHALL não criar notificação
4. WHEN o destinatário chama `GET /api/v1/notifications` THEN the system SHALL devolver só as notificações dele, por `id` decrescente, com `limit` de 1 a 50 (padrão 20) e `nextCursor` nulo na última página
5. IF `limit` está fora de 1-50 ou o `cursor` é inválido THEN the system SHALL responder 400 `validation_failed` ou 400 `invalid_cursor`
6. WHILE o conteúdo de origem está `ACTIVE` the system SHALL devolver `actor` (id e nickname atual) e `preview` de até 200 caracteres, no formato de `ContentTargetDto`
7. IF o conteúdo de origem foi apagado ou removido THEN the system SHALL manter a notificação, com o `status` do conteúdo e `actor` e `preview` nulos
8. The system SHALL ler uma página de notificações com um número de statements que não cresce com o tamanho da página

### S2: a falha do aviso não perde nem impede nada (P1)

A publicação sempre conclui, e o aviso chega mesmo depois de uma falha.

**Acceptance Criteria**

9. IF o listener falha THEN the system SHALL responder à criação com 201, manter o conteúdo salvo e deixar a publicação como `FAILED` em `event_publication`
10. IF a transação do conteúdo sofre rollback THEN the system SHALL não deixar linha em `event_publication` nem em `notification`
11. IF `DomainEvents.publish` é chamado fora de uma transação THEN the system SHALL lançar erro sem publicar
12. WHEN uma publicação `FAILED` com mais de 1 minuto e menos de 10 tentativas é reenviada e o listener tem sucesso THEN the system SHALL criar exatamente uma notificação por destinatário e apagar a publicação
13. IF uma publicação já tem 10 tentativas THEN the system SHALL mantê-la como `FAILED` sem novo reenvio e registrar um log de aviso
    - 9 tentativas → reenviada; 10 → não
14. WHILE uma publicação está há mais de 5 minutos em `PUBLISHED`, `PROCESSING` ou `RESUBMITTED` the system SHALL marcá-la como `FAILED`
15. IF o mesmo evento é entregue duas vezes THEN the system SHALL manter uma única notificação por destinatário e conteúdo
16. The system SHALL falhar um teste de arquitetura quando uma classe diferente de `shared.DomainEvents` usa `ApplicationEventPublisher`

### S3: menção na publicação (P1)

Quem é citado por `@nickname` recebe um aviso.

**Acceptance Criteria**

17. WHEN um post ou comentário é criado com `@nickname` de outro usuário no corpo THEN the system SHALL criar uma notificação `MENTION` para ele, sem diferenciar maiúsculas
    - `@Student` e nickname `student` → avisa; `a@student.com` → não avisa; `@student_x` não avisa `student`; `(@student)` → avisa
18. IF o `@nickname` está só no título de um post THEN the system SHALL não criar notificação
19. IF o nickname não existe ou é o do próprio autor THEN the system SHALL publicar normalmente, sem erro e sem aviso para ele
20. IF o corpo menciona mais de 10 usuários THEN the system SHALL avisar só os 10 primeiros, na ordem em que aparecem
    - mesma pessoa repetida conta uma vez; inexistentes e o próprio autor não contam
21. IF a pessoa respondida também é mencionada no comentário THEN the system SHALL criar uma única notificação, do tipo `REPLY`
22. WHEN o mencionado não pode escrever na categoria por restrição de curso THEN the system SHALL criar a notificação mesmo assim
23. The system SHALL ligar a menção ao usuário que tinha o nickname no momento da publicação
    - nickname trocado antes de o listener rodar → o aviso vai para o dono original

### S4: menção acrescentada na edição (P2)

Quem é citado numa edição também é avisado, uma vez só.

**Acceptance Criteria**

24. WHEN o autor edita o corpo de um post ou comentário e acrescenta uma menção THEN the system SHALL criar uma notificação `MENTION` para quem ainda não tinha aviso daquele conteúdo
25. IF a edição mantém, remove ou repõe uma menção já avisada THEN the system SHALL não criar outra notificação nem apagar a existente
26. IF a edição de um comentário menciona a pessoa respondida THEN the system SHALL não criar notificação `MENTION` para ela
27. IF a edição é recusada (`not_author`, `content_removed`, `edit_window_closed`) THEN the system SHALL não publicar evento

### S5: lidas e não lidas (P2)

O usuário sabe quantos avisos faltam ler e os marca.

**Acceptance Criteria**

28. WHEN o destinatário chama `GET /api/v1/notifications/unread-count` THEN the system SHALL devolver em `count` o total de notificações dele sem leitura, inclusive as de conteúdo removido
29. WHEN o destinatário chama `POST /api/v1/notifications/{id}/read` THEN the system SHALL responder 204 e passar a devolver `read` verdadeiro
    - repetir a chamada → 204, sem mudar a data da primeira leitura
30. IF o id não existe ou é de outro usuário THEN the system SHALL responder 404 `notification_not_found`
31. WHEN o usuário chama `POST /api/v1/notifications/read-all` THEN the system SHALL responder 204 e marcar como lidas todas as não lidas dele, sem tocar nas de outros
32. IF o usuário está banido THEN the system SHALL responder 403 `user_banned` nas duas rotas de marcar e 200 nas duas de leitura
33. The system SHALL não aplicar rate limit às duas rotas de marcar como lida, listadas como rotas livres (AD-033)
    - um STUDENT que repete `read-all` além de qualquer limite configurado → sempre 204, nunca 429

## Out of scope

| Excluded | Why |
| --- | --- |
| E-mail, push e tempo real (SSE) | canal escolhido: só no app, com consulta à API |
| Preferências de notificação e expiração | fora desta entrega |
| Avisos de voto, moderação e resultado de denúncia | só resposta e menção |
| Menções resolvidas na resposta de post e comentário | Fase 4, junto do front |
| Telas | o front é da Fase 4 |
| Tela ou rota para reprocessar publicações `FAILED`, métricas e lock entre réplicas | operação; revisitar na Fase 4 |
| Avisos para conteúdo publicado antes desta entrega | sem backfill |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Canal | só no app | proposta aceita: "ok" | y |
| Destinatário de resposta | só o autor direto | proposta aceita: "ok" | y |
| Onde `@nickname` vale | corpo de post e de comentário | proposta aceita: "ok" | y |
| Edição, limite, duplicidade e conteúdo removido | critérios 7, 20, 21, 24 e 25 | proposta aceita: "ok" | y |
| Leitura | listar, contar, marcar uma ou todas | proposta aceita: "ok" | y |
| Recuperação e persistência | door 2 | proposta aceita: "ok" | y |
| Rate limit nas rotas de marcar como lida | não se aplica, critério 33 | usuário: "Rotas de marcar notificação como lida não entram no rate limit" | y |
| Fronteira do `@nickname` | `@` no início ou depois de caractere fora de `[A-Za-z0-9_]`, seguido da maior sequência de `[A-Za-z0-9_]` | evita avisar a partir de um e-mail; usuário: "Concordo com a suposição 1 e 2" | y |
| Conteúdo removido antes de o listener rodar | o aviso é criado e aparece como no critério 7 | um caminho só para conteúdo removido; usuário: "Concordo com a suposição 1 e 2" | y |
| Comentário ativo em post removido | vale o estado do comentário | é o que a fila de denúncias já faz; usuário: "concordo com a suposição" | y |

**Open questions:** none - all resolved or logged above.

## Sources

- `request.md` - o pedido, verbatim
- `ROADMAP.md`, Fase 3 - "Notificações (respostas e menções)"
- `.specs/STATE.md`, AD-035 e AD-036 - decisões desta fase
- https://docs.spring.io/spring-modulith/reference/events.html e https://docs.spring.io/spring-modulith/reference/appendix.html - registro de eventos, propriedades e DDL (2.2.0)
