# Contratos de módulo: raiz só com interfaces e dados

**Approved**: 2026-12-05 - user: "aprova plano, utilize worktrees e 3 subagentes no meio"
**Settled mid-build:** (a door 4 foi acrescentada e as premissas sobre `Post.body` e `Markdown.preview` foram reescritas pelo construtor durante o build, sem confirmação do usuário) 2026-12-05, execução em três ondas: S1 e a parte de `shared` da S4 em série; depois três subagentes em worktrees (A: `content` e fatias, S2; B: `moderation` e `notification`, S3; C: `security`, `docs` e `health`, resto da S4); integração e fechamento em série - user: "aprova plano, utilize worktrees e 3 subagentes no meio" (sobre a organização em ondas proposta antes)
**Review:** sent at e2c9afa (base 35efa50)
**Fix pass:** done - achado 1: a regra das raízes permite funções de topo só pelo nome e recusa corpo padrão em interface e função em `object`, classe `sealed` ou lambda de `companion`; 2 e 3: fixtures com fatias aninhadas e um `Impl` errado de cada jeito; 4: `RateLimitProperties` e `RateDecision` em `security.internal`, `CourseDto` em `profile.internal`; 5: `ProblemWriter` declara só `write`, e há teste para função de contrato que ninguém chama; 6: tabela das portas, status das AD antigas, KDoc desatualizados e teste de import para `const val` de `internal` alheio. Mantidos: `data class` com função ou propriedade derivada na raiz (a door 1 a admite), inclusive `MarkdownSource.trimmed` (door 4)

## Problem

Os módulos da API dependem uns dos outros por classes concretas: `comment` recebe o `PostService` inteiro para usar quatro consultas, e `moderation` e `notification` recebem o `ContentModerationService` com a implementação junto. A raiz de cada pacote mistura contrato, regra, controller e tipos HTTP. O Spring Modulith não separa as três fatias de `content`. O usuário: "as vantagens que vejo no desenvolvimento agêntico é o agente ler apenas a interface quando precisar utilizar um módulo, e não toda a implementação".

Quando isto for entregue, quem precisa usar um módulo ou uma fatia lê só os arquivos da raiz do pacote, e o build falha se uma implementação aparecer ali ou for usada de fora.

## Shape

Reusa os pacotes `internal` que já existem, o `ModularityTest` e o ArchUnit já presente no classpath de teste; nenhum comportamento muda. As regras de negócio continuam puras e testadas sem Spring (as que cruzam unidades, atrás de interfaces) e em services testados contra o Postgres; as invariantes de estrutura rodam em `br.edu.ctforum.architecture`.

1. uma requisição HTTP -> controller em `<unidade>.internal` (door 1) - chama a implementação da própria unidade
2. `<Nome>ServiceImpl` em `<unidade>.internal` (door 2) - executa a regra, usa os próprios repositórios
3. para dados de outra unidade -> interface `<Nome>Service` na raiz dela (door 1) - devolve só tipos da raiz
4. `shared` (exists) - publica eventos, escreve problemas e codifica cursores por interfaces (door 1)
5. out: a mesma resposta de hoje; `notification` consome o evento pelo listener movido (door 3)

```mermaid
flowchart LR
    H["requisição"] --> C["1. controller em `<unidade>.internal` (door 1)"]
    C --> I["2. `<Nome>ServiceImpl` em `<unidade>.internal` (door 2)"]
    I --> A["3. interface `<Nome>Service` na raiz de outra unidade (door 1)"]
    I --> S["4. `shared` (exists), interfaces (door 1)"]
    S --> N["5. out: mesma resposta, listener em `notification.internal` (door 3)"]
```

Uma **unidade** é: `profile`, `moderation`, `notification`, `security`, `shared`, `docs`, `health` e cada fatia `content.category`, `content.post`, `content.comment`. A raiz de `content` é o que o módulo `content` publica.

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | "service público" passa a ser uma interface na raiz; a classe com o nome `<Nome>Service` deixa de existir como classe |
| stored data | `event_publication.listener_id` das publicações pendentes é reescrito para o novo nome do listener (door 3) |
| readers | testes de unidade e de integração (imports e beans injetados); `db.migration.V25__PostBodyTextBackfill` (importa `Markdown`); `EventPublisherArchitectureTest` (quem pode publicar); `build.gradle.kts` só se citar classe movida; `packages/api/CLAUDE.md`; AD-009, AD-014, AD-021, AD-036, AD-040/041/042 (ver AD-047 e AD-048) em `.specs/STATE.md` |

Data: none - nenhuma entidade ou tabela nova; só o valor de `listener_id` (door 3).

## Surface

None - nothing consumed outside. Rotas, corpos, status e códigos de erro não mudam.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| door 1: conteúdo da raiz de uma unidade | a raiz tem só interfaces, `data class`, `enum`, tipos `sealed` de dados, anotações e `const val`; todo o resto fica em `<unidade>.internal` (subpacotes livres). Exceções nomeadas: `ForumApiApplication`, `shared.UuidEntity`, `shared.ApiException`, `shared.subjectId`, `shared.isStaff` | interface espelhando o service inteiro: obrigaria os tipos HTTP a ficar na raiz e o agente voltaria a ler tudo |
| door 2: nomes | interface `PostService` em `content.post`, com só o que outra unidade chama; classe `PostServiceImpl` em `content.post.internal`, com todos os métodos; o controller da unidade depende do `Impl`. Unidade que ninguém chama não ganha interface | `PostApi` + `PostService`: rejeitada pelo usuário na escolha |
| door 3: listener movido | `V28__notification_listener_moved.sql` troca `br.edu.ctforum.notification.NotificationListener` pelo nome qualificado em `notification.internal` dentro de `event_publication.listener_id` | mover sem migração: publicações pendentes ficariam órfãs; deixar na raiz: implementação no contrato |
| door 4: contratos que cruzam as ondas paralelas | `content.ContentModerationService` mantém as quatro funções; `content.ContentPolicy` e `content.Markdown` são interfaces com esses nomes, `Markdown` com `accept`, `plainText` e `preview`; `shared.IdCursor`, `ProblemWriter`, `DomainEvents` e `profile.*` ficam como a onda 0 os deixou; o recorte de espaços do corpo, que os DTOs de request chamam sem bean, vira a `data class content.MarkdownSource(raw)` com a propriedade `trimmed` | função solta ou `companion` na raiz: contraria a door 1; repetir o recorte em `post` e `comment`: duas cópias de uma regra |

- Nothing else in this change is hard to reverse
- As portas 1 e 2 viram uma AD em `.specs/STATE.md`, que reafirma AD-021 com a nova regra

## Criteria

### S1: `profile` é consumido só por interfaces, e o teste de arquitetura existe (P1)

A regra nasce em um módulo inteiro, de ponta a ponta.

**Acceptance Criteria**

1. The system SHALL have na raiz de `br.edu.ctforum.profile` somente tipos permitidos pela door 1, com `ProfileService` e `CourseService` como interfaces e `ProfileServiceImpl`, `CourseServiceImpl`, os controllers e o filtro de escrita em `profile.internal`
2. IF uma classe concreta, um `object` ou uma função de topo fora da lista de exceções estiver na raiz de uma unidade já convertida THEN o teste de arquitetura SHALL falhar citando o nome dela
   - `class` com `@Service` na raiz → falha; `object` de política na raiz → falha; `data class` com `companion` que tem função → falha; `interface`, `data class`, `enum`, `const val` → passa
3. WHEN o teste de arquitetura roda contra um exemplo que viola a regra THEN o teste SHALL detectar a violação, provando que a regra não é vazia
4. WHEN um usuário banido faz uma escrita em `/api/v1/**` THEN the system SHALL responder 403 `user_banned` antes da checagem de papel, como hoje

### S2: `content` e suas fatias são consumidos só por interfaces (P1)

As três fatias passam a ter a mesma fronteira que os módulos.

**Acceptance Criteria**

5. The system SHALL have na raiz de `content`, `content.category`, `content.post` e `content.comment` somente tipos permitidos pela door 1, com `Markdown`, `Mentions` e `ContentPolicy` como interfaces na raiz de `content`, e suas implementações, os controllers, os tipos HTTP usados só por eles e os cursores em pacotes `internal`
6. The system SHALL declarar em cada interface de fatia apenas funções chamadas por outra unidade, com parâmetros e retornos vindos de raízes, da biblioteca padrão ou de `shared`
7. IF uma classe de uma fatia de `content` depender do `internal` de outra fatia ou de `content.internal` THEN o teste de arquitetura SHALL falhar
   - `content.comment` → `content.post.internal.PostServiceImpl` → falha; `content.comment` → `content.post.PostService` → passa; `content.comment` → `content.internal.MarkdownImpl` → falha; `content.comment` → `content.Markdown` → passa
8. IF a raiz de `content` depender do `internal` de uma fatia THEN o teste de arquitetura SHALL falhar
9. WHEN o build roda THEN `openapi.json` SHALL ser idêntico ao do commit base
10. WHEN um post é criado ou tem o corpo editado THEN the system SHALL gravar em `body_text` a leitura do corpo novo, e a busca SHALL achá-lo pelo texto novo

### S3: `moderation` e `notification` seguem a regra sem perder eventos (P1)

Os dois módulos consumidores ficam dentro do padrão, e o que estava pendente continua entregável.

**Acceptance Criteria**

11. The system SHALL have as raízes de `moderation` e `notification` somente tipos permitidos pela door 1, com controllers, services, políticas, cursores e o listener em `internal`
12. WHEN a V28 roda sobre uma publicação pendente gravada com o `listener_id` antigo THEN the system SHALL reescrevê-lo para o nome novo, e o reenvio SHALL criar a notificação
    - `...notification.NotificationListener.on(...PostPublished)` → `...notification.internal.NotificationListener.on(...PostPublished)`; `listener_id` de outro listener → sem mudança
13. The system SHALL manter nomes, pacotes e formato das classes de evento (AD-038): as amostras congeladas do `EventContractTest` passam sem edição

### S4: `shared`, `security`, `docs` e `health` fecham a regra no código todo (P1)

A regra deixa de ter lista de unidades pendentes.

**Acceptance Criteria**

14. The system SHALL have `DomainEvents`, o escritor de problemas e o cursor por id como interfaces em `shared`, com `<Nome>Impl` em `shared.internal`, junto do handler de exceções, do relógio e do reenvio de eventos
15. The system SHALL have as raízes de `security`, `docs` e `health` somente tipos permitidos pela door 1
16. The system SHALL aplicar o teste de arquitetura a todo pacote de `br.edu.ctforum` fora de `internal`, sem lista de unidades pendentes, de modo que uma unidade nova já nasce coberta
17. IF uma classe que não seja a implementação de `DomainEvents` usar `ApplicationEventPublisher` THEN o teste de arquitetura SHALL falhar (AD-036)
18. IF uma classe `<Nome>Impl` estiver fora de um pacote `internal` ou não implementar a interface `<Nome>` da raiz da sua unidade THEN o teste de arquitetura SHALL falhar
19. IF um módulo depender do `internal` de outro THEN o `ModularityTest` SHALL falhar, como hoje

## Out of scope

| Excluded | Why |
| --- | --- |
| mudar rotas, regras, SQL ou mensagens de erro | é só reorganização |
| separar em módulos Gradle | o pedido é sobre raiz e `internal` |
| reorganizar os testes | seguem a AD-046; mudam só imports, tipos injetados e as regras de arquitetura |
| fatiar `content.internal` ou novas fatias | não pedido |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| `Markdown`, `Mentions` e `ContentPolicy` | interfaces na raiz de `content`, com `MarkdownImpl`, `MentionsImpl` e `ContentPolicyImpl` em `content.internal`; nenhuma fatia usa `content.internal` | usuário em 2026-12-05: "Crie interfaces também para markdown, mentions e content policy" | y |
| como a entidade `Post` mantém `body_text` sem alcançar o `MarkdownImpl` | `body` e `bodyText` passam a ter setter `protected` (o Kotlin não aceita setter privado em propriedade aberta do JPA); o construtor e `rewrite(body, markdown)` recebem a interface `Markdown` e gravam os dois campos juntos | mantém a garantia da AD-041: não há como gravar o corpo sem a leitura dele; a entidade não recebe bean | y |
| lógica solta que hoje cruza unidades | `categoryNotFound()` vira `CategoryService.requireExists(id)`; `ContentTargetDto.cut` vira `Markdown.preview(text)`, o corte de um texto já lido, e `PREVIEW_LENGTH` fica no DTO; `courseNotFound()` só é usada em `profile` e vai para `profile.internal` | a door 1 não admite lógica solta na raiz | y |
| `RateLimitRoutes` (usado por `docs`) e `ProblemWriter.CODES` (usado por `ApiException` e `docs`) | `RateLimitRoutes` vira interface na raiz de `security`, com `RateLimitRoutesImpl` em `security.internal`; a lista de códigos passa para o `companion` de `ApiException`, que só guarda o dado | door 1 e door 2; o primeiro é regra, o segundo é lista fixa | y |
| onde fica a documentação do contrato | o KDoc de cada função cruzada passa para a interface, com retorno e erros; o `Impl` não o repete | o agente lê só a interface | y |
| organização dentro de `internal` | controllers e seus tipos HTTP ficam direto em `internal`, sem subpacote `web`, junto das implementações; entidades e repositórios ficam onde estão | usuário em 2026-12-05: "Controllers ficam em `internal` mesmo, sem `web`" | y |
| `db.migration` | pode importar `internal` (a V25 usa `Markdown`) | migração já aplicada, fora de `br.edu.ctforum` | y |
| testes | podem usar `internal` e injetar o `Impl` | testam a implementação; AD-046 | y |
| escopo da interface, nomes, alcance, exceções de `shared`, listener | doors 1 a 3 | respostas do usuário em 2026-12-05: "Só o que outros usam", "PostService + PostServiceImpl", "Tudo, inclusive shared", "Lista curta de exceções", "Mover com migração" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/module-contracts/request.md` - binding - o pedido do usuário
- `.specs/STATE.md` AD-021, AD-036, AD-037, AD-038, AD-046 - binding - restrições vigentes
