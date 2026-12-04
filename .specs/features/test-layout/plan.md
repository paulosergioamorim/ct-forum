# Layout dos testes: unitários e integração

**Approved**: 2026-12-04 - user: "coloque subpastas também em content e implemente"
**Settled mid-build:** 2026-12-04, testes que passam a chamar o serviço direto deixam de cobrir a rota - user: "mantenha ao menos um teste de sucesso via HTTP no ControllerTest" (critério 16)
**Review:** sent at c7e453e (base 6835470)
**Fix pass:** done - achado 1: testes por HTTP para o `period` padrão, o `categoryId` da busca, o cursor da lista de comentários, o usuário que lê, o voto -1 e os campos de notificação e de caso da fila (as mutações do revisor nos controllers voltam a falhar); 2: testes de Service para renomear e listar cursos, ordem das categorias e das notificações, contagem de não lidas, ban e unban, edição e exclusão de comentário; 3: linhas do critério 52 no `map.md`; 4: comando de teste único no `CLAUDE.md` e no `README.md`; 5: os testes de concorrência voltam a conferir o 409. `PostControllerTest` ficou com 428 linhas, dentro do "cerca de 400"

## Problem

Os testes da API são agrupados por módulo e funcionalidade, e um mesmo arquivo cobre contrato HTTP, regra de negócio e banco. Quem mantém o projeto não sabe pelo caminho se um teste precisa de Spring e Docker, nem onde está o teste de um Controller ou de um Service. Nenhum Service é testado diretamente. O usuário: "cada arquivo testa verticalmente um módulo por completo (controller, lógica de negócio, integração). Isso não ficou bom".

Quando isto for entregue, o caminho de um teste diz o tipo (unitário ou integração), o módulo e a classe testada.

## Shape

Reusa os testes, as asserções e os fixtures de `support` que já existem; nenhum código de produção muda. As regras continuam testadas onde rodam: as puras sem Spring, as que dependem de SQL ou Spring contra o Postgres do Testcontainers.

1. teste unitário -> `br/edu/ctforum/<módulo>/` (door 1) - sem Spring e sem container
2. teste de integração -> `br/edu/ctforum/integration/<módulo>/` (door 1) - Spring e Postgres do Testcontainers
3. `ControllerTest` -> HTTP via `MockMvc`: status, autenticação, papéis, filtros, validação de entrada, JSON e códigos de erro (door 2)
4. `ServiceTest` -> chama o bean do serviço: ordenação, paginação, regras de domínio (`ApiException`), efeitos no banco, eventos e número de comandos SQL (door 2)
5. out: `./gradlew build` roda os dois tipos juntos, como hoje

```mermaid
flowchart LR
    T["teste (door 1)"] --> U["1. `br/edu/ctforum/<módulo>/` (door 1)"]
    T --> I["2. `br/edu/ctforum/integration/<módulo>/` (door 1)"]
    I --> C["3. `ControllerTest` (door 2)"]
    I --> S["4. `ServiceTest` (door 2)"]
    U --> B["5. out: `./gradlew build` (exists)"]
    C --> B
    S --> B
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nenhum termo muda |
| stored data | nothing to migrate |
| readers | `packages/api/build.gradle.kts` (`updateOpenApi` nomeia `OpenApiContractTest`); `packages/api/CLAUDE.md` (cita `FeedNewTest` e `FeedTopTest` como guardas de N+1); AD-043 em `.specs/STATE.md` |

Data: none - só código de teste.

### Destino de cada arquivo

Caminhos relativos a `packages/api/src/test/kotlin/br/edu/ctforum/`.

| Hoje | Depois |
| --- | --- |
| `content/ContentPolicyTest`, `ContentPolicyEditWindowTest`, `ContentPolicyMentionTest`, `category/ContentPolicyCourseTest`, `comment/ContentPolicyCommentTest` | `content/ContentPolicyTest` |
| `content/markdown/MarkdownAcceptTest`, `MarkdownFuzzTest`, `MarkdownMentionTest`, `MarkdownPlainTextTest` | `content/markdown/`, sem mudança |
| `content/post/PostTest`, `FeedNewTest`, `FeedTopTest`, `FeedHotTest`, `SearchTest` | `integration/content/post/PostControllerTest`, `PostServiceTest`, `PostServiceFeedTest`, `PostServiceSearchTest` |
| `content/post/PostVoteTest` | `integration/content/post/PostVoteControllerTest`, `PostVoteServiceTest` |
| `content/comment/CommentTest` | `integration/content/comment/CommentControllerTest`, `CommentServiceTest` |
| `content/comment/CommentVoteTest` | `integration/content/comment/CommentVoteControllerTest`, `CommentVoteServiceTest` |
| `content/category/CategoryTest`, `CategoryCourseTest` | `integration/content/category/CategoryControllerTest`, `CategoryServiceTest` |
| `content/EditWindowTest`, `markdown/MarkdownWriteTest`, `MarkdownSearchTest` | repartidos entre `PostService`, `PostServiceSearch`, `PostServiceMarkdown`, `CommentService` e `CommentServiceMarkdown`; o recuo da primeira linha vai para `integration/content/post/PostControllerMarkdownTest` |
| `content/markdown/MarkdownPreviewTest` | `integration/content/markdown/`, mesmo nome: cobre notificações e fila de moderação, não é de um Controller nem de um Service |
| `content/markdown/MarkdownSearchMigrationTest` | `integration/content/markdown/`, mesmo nome |
| `moderation/ModerationPolicyTest`, `ReportPolicyTest` | `moderation/`, sem mudança |
| `moderation/BanTest`, `RemovalTest` | `integration/moderation/ModerationControllerTest`, `ModerationServiceTest` |
| `moderation/ReportTest` | `integration/moderation/ReportControllerTest`, `ReportServiceTest` |
| `moderation/ReportQueueTest` | `integration/moderation/ReportQueueControllerTest`, `ReportQueueServiceTest` |
| `notification/NotificationPolicyTest` | `notification/`, sem mudança |
| `notification/NotificationReadTest` | `integration/notification/NotificationControllerTest`, `NotificationServiceTest` |
| `notification/NotificationReplyTest`, `NotificationMentionTest`, `NotificationMentionCapTest`, `NotificationEditTest`, `NotificationDeliveryTest`, `content/markdown/MarkdownMentionNotificationTest` | `integration/notification/NotificationListenerReplyTest`, `NotificationListenerMentionTest`, `NotificationListenerMentionCapTest`, `NotificationListenerEditTest`, `NotificationListenerDeliveryTest` (os testes de menção em Markdown e o da tabela grande entram no de menção) |
| `notification/NotificationReadRateLimitTest` | `integration/notification/`, mesmo nome |
| `profile/NicknameGeneratorTest`, `ProfilePolicyTest` | `profile/`, sem mudança |
| `profile/CourseTest` | `integration/profile/CourseControllerTest`, `CourseServiceTest` |
| `profile/MeTest`, `MeNicknameTest`, `ProfileLookupTest` | `integration/profile/MeControllerTest`, `ProfileServiceTest` |
| `profile/ProfileConcurrencyTest`, `WriteGateTest`, `WriteGateCoverageTest` | `integration/profile/`, mesmos nomes |
| `security/ratelimit/RateLimiterTest` | `security/RateLimiterTest` |
| `security/SecurityTest`, `KeycloakLoginTest`, `ratelimit/RateLimit{Actions,Config,Post,Precedence}Test` | `integration/security/`, mesmos nomes |
| `architecture/ModularityTest`, `EventPublisherArchitectureTest` | `architecture/`, sem mudança |
| `architecture/EntityAssociationTest`, `EventContractTest`, `SchemaValidationTest` | `integration/architecture/`, mesmos nomes |
| `web/ApiExceptionTest`, `ProblemCodesTest` | `web/`, sem mudança |
| `web/ErrorAndConfigTest`, `HealthAndErrorsTest`, `OpenApiContractTest`, `ValidationProblemTest` | `integration/web/`, mesmos nomes |
| `support/*`, `gateprobe/*` | sem mudança de lugar |

Um arquivo da coluna "Depois" que não receber nenhum teste não é criado. Um que passar de cerca de 400 linhas é dividido por operação (`<Classe><Operação>Test`).

## Surface

None - nothing consumed outside

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. pastas e pacotes | `br.edu.ctforum.<módulo>` para unitários, `br.edu.ctforum.integration.<módulo>` para integração; em `content`, nos dois lados, as subpastas `category`, `post`, `comment` e `markdown` (a `ContentPolicyTest` fica na raiz de `content`) | pasta `unit/`: o usuário aceitou a leitura sem ela; `content` sem subpastas: recusado pelo usuário |
| 2. papel de cada arquivo | `<Classe>ControllerTest` por HTTP; `<Classe>ServiceTest` chamando o bean com Postgres real; `<Módulo>PolicyTest` e demais puros sem Spring | Service unitário com MockK: dependência nova, e ordenação, cursor e contagem de votos estão no SQL que o mock substitui |

- Nothing else in this change is hard to reverse

## Criteria

### S1: o caminho diz se o teste é de integração (P1)

Os arquivos que só mudam de lugar ou se juntam vão para o destino da tabela.

**Acceptance Criteria**

1. The system SHALL manter fora de `br.edu.ctforum.integration` e de `support` só testes que rodam sem contexto Spring e sem container
2. The system SHALL manter em `br.edu.ctforum.integration.<módulo>` todo teste que sobe Spring ou container
3. WHEN `./gradlew updateOpenApi` roda THEN the system SHALL executar `OpenApiContractTest` no pacote novo
4. The system SHALL juntar os cinco arquivos de `ContentPolicy` em `content/ContentPolicyTest` com os mesmos casos

### S2: posts testados por Controller e por Service (P1)

Posts, feed, busca e votos de post seguem os papéis da door 2.

**Acceptance Criteria**

5. The system SHALL chamar o bean do serviço, sem `MockMvc` no ato testado, em todo teste de um `ServiceTest`
   - ordenação `hot` → `PostServiceFeedTest` chama `PostService.feed`; `sort=HOT` recusado na query → `PostControllerTest`
6. IF uma regra é recusada dentro do serviço THEN o `ServiceTest` SHALL conferir o status e o `code` da `ApiException`
   - `limit=51` no feed → 400 `validation_failed`; cursor de outro `sort` → 400 `invalid_cursor`
7. The system SHALL deixar em um `ControllerTest` todo caso cuja resposta vem de fora do serviço: token, papel, `user_banned`, rate limit, Bean Validation e formato do JSON

### S3: comentários e categorias (P1)

Comentários, votos de comentário e categorias seguem os mesmos papéis.

**Acceptance Criteria**

8. The system SHALL aplicar os critérios 5 a 7 aos arquivos de `Comment`, `CommentVote` e `Category`

### S4: moderação (P2)

Banimento, remoção, denúncias e fila seguem os mesmos papéis.

**Acceptance Criteria**

9. The system SHALL aplicar os critérios 5 a 7 aos arquivos de `Moderation`, `Report` e `ReportQueue`

### S5: notificações (P2)

A leitura e o consumo de eventos ficam separados.

**Acceptance Criteria**

10. The system SHALL testar a geração de notificações nos arquivos `NotificationListener*Test`, disparando os eventos pelos serviços que os publicam
11. The system SHALL aplicar os critérios 5 a 7 a `NotificationController` e `NotificationService`

### S6: perfil e registro (P2)

Perfil e cursos seguem os mesmos papéis, e a convenção fica registrada.

**Acceptance Criteria**

12. The system SHALL aplicar os critérios 5 a 7 aos arquivos de `Me`, `Profile` e `Course`
13. The system SHALL registrar em `.specs/STATE.md` uma decisão que substitui a AD-043 e atualizar `packages/api/CLAUDE.md`
14. The system SHALL listar em `.specs/features/test-layout/map.md` o destino de cada um dos 435 casos executados hoje, sem nenhuma asserção removida
    - um caso que confere HTTP e regra pode virar dois, e os dois aparecem no mapa
15. WHEN `./gradlew build` roda ao fim de cada slice THEN the system SHALL passar com pelo menos 435 casos executados

### Todas as slices

**Acceptance Criteria**

16. The system SHALL manter, no `ControllerTest` de cada controller, ao menos um teste de sucesso via HTTP para cada rota dele, conferindo o status e o corpo quando houver

## Out of scope

| Excluded | Why |
| --- | --- |
| mover regras dos Services para as Policies | mexe em código de produção |
| MockK ou outra biblioteca de mock | decisão do usuário: Service com Postgres real |
| tarefas Gradle separadas para unitários e integração | não foi pedido |
| testes de regras novas | a reorganização preserva a cobertura atual |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| lugar dos unitários | direto por módulo, sem pasta `unit/` | usuário: "ok nas recomendações" | y |
| teste de Service | integração, chamando o bean, com Postgres do Testcontainers | usuário: "ok nas recomendações" | y |
| arquivos grandes | um por classe testada, dividido por operação acima de umas 400 linhas | usuário: "ok nas recomendações" | y |
| demais testes | mesma regra de tipo e área, mantendo o nome | usuário: "ok nas recomendações" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/test-layout/request.md` - binding - o pedido
