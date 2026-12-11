# Request: api-code-smells

The user's message, verbatim (2026-12-10), the argument of `/goal`:

> corrija todos os code smells detectados pelo ai-memory, vá atualizando conforme corrigindo

"Os code smells detectados pelo ai-memory" is the page `notes/api-code-smells-2026-12-08.md` of the ai-memory wiki, whose open items the user had just read in this conversation. The open items of that page, verbatim:

> 4. [aberto] `CourseServiceImpl` faz o pré-check `nameExists` e também captura `DataIntegrityViolationException`; o catch sozinho basta. Em `CategoryServiceImpl`, o pré-check só existe para a ordem "nome antes de slug" e fica.
> 5. [aberto] `AccountData` + `HeldData` existem só para `ExportService`: juntar.
>
> ## Duplicação (aberto)
> - `ApiException` construída à mão: `validation_failed` 11 vezes, `content_removed` 6, `post_not_found` 5, `comment_not_found` 4.
> - `PostVoteService.requireActive` e `CommentVoteService.requireActive` reimplementam o find + a policy.
> - `ReportQueueService.resolve` repete o remover + registrar de `ModerationService.removePost/removeComment`.
> - `ProblemWriter.write(title=...)`: a maioria dos chamadores passa `reasonPhrase`.
> - 5 classes vazias `XSchedulingConfig @EnableScheduling` (attachment, account, moderation, shared, security); basta uma.
>
> ## Cerimônia causada pela AD-047 (aberto, exige revisar a AD)
> - `ContentModerationService`/`Impl` só repassam para `PostService`/`CommentService.removeByModerator`, e a moderação já depende de `content::post`/`content::comment`.
> - `WriteGate`/`WriteGateImpl`/`WriteGateFilter`, o mesmo trio em `ErasedAccountGate`, e `RequestPaths` com interface + bean para função pura.
> - `ContentPolicy` é um bean "No I/O" que hospeda a lógica de menções, que pertence a `MentionsImpl`. Sintoma: `ReportPolicy.requireReportable` recebe a `ContentPolicy` como parâmetro.
>
> ## Menores (aberto)
> - `List<Array<Any>>` com casts em `PostRepository.countCommentsOf` e `AttachmentRepository.countByPosts`: usar uma projeção.
> - Três formas de ler o JWT: `@AuthenticationPrincipal`, `authentication.principal as Jwt` (`MeController`, `ModerationController`) e `SecurityContextHolder` nos filtros.
> - A validação "nenhum campo enviado" fica no controller em `MeController` e no service em `PostServiceImpl.edit`.
> - `period` é String, com `PERIODS`/`PERIOD_DAYS`, enquanto `sort` é o enum `FeedSort`.
> - "Está ativo?" aparece de três formas: `isVisible`, `== ACTIVE` e `requireActive`.
> - `SearchResult.author` é anulável, mas o KDoc diz que está sempre presente. `Post.toResponse` usa `requireNotNull(id)` enquanto o resto usa `getId()`.
> - `ReportCaseRepository` também guarda as queries da tabela `report`.
> - `ExportSection.field` precisa bater à mão com o nome do campo de `AccountExportResponse`.

The same page records two things that are not to be changed: the notification preview cut twice is intentional, and the user decided there is no exception to the rule of no Hibernate association.

Captures: none.
