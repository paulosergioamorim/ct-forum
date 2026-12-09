# Request: api-cursor-page

The user's messages, verbatim (2026-12-08), in the conversation that led to this feature. The first asked for the next code smells in ai-memory (`notes/api-code-smells-2026-12-08.md`), and item 3 of "Maiores cortes de LOC" is the one this feature fixes:

> Paginação repetida em 5 serviços: `DEFAULT_LIMIT`/`MAX_LIMIT` em 4 lugares e `limit ?: 20` hardcoded no `PostController`, com o mesmo padrão size+1/take/nextCursor. Extrair um helper em `shared`.

> - O padrão size+1 / take / nextCursor se repete. A nota sugere um helper em shared. onde isso se repete? Porque eu vi também <Slice>Page em vários slices, que tinha items e nextCursor, sempre

> confira o formato JSON das 5 páginas e proponha o helper

> O Spring já não tem um tipo de dados para paginação? Existe uma interface Page<> e um PagedModel, mas lembro dele não ser por cursor, e sim por pageSize e page

> sim, teste o Slice num repositório nativo

> qual a diferença entre Slice<T> e Page<T>. Não tem nenhum usuário ainda, tudo bem modificar o openapi

> diferença entre List<> e Slice<>

> E como mapear o Slice<> para CursorPage

> sim, abra a feature com esse plano

"Esse plano" is the plan sketched in the conversation:
1. `PageLimit` in `shared`: default 20, maximum 50, 400 `validation_failed` outside 1..50 (constants and check repeated in 4 services today).
2. `CursorPage<T>` in `shared` (`items`, `nextCursor`), replacing `ReportQueuePage`, `CommentPageResponse`, `NotificationPage`, `FeedPage` and `SearchPage`; the `openapi.json` may change.
3. The repositories that return `List` with `size + 1` or `LIMIT :limit` return `Slice<T>` and take a `Pageable`; the service uses `content` and `hasNext()`.
4. `fun <R> Slice<R>.nextCursor(cursorOf: (R) -> String): String?` in `shared`; the caller maps the items.

Tested in a throwaway experiment (reverted): a native `GROUP BY`/`HAVING` query of `ReportCaseRepository` returning `Slice<CaseRow>` with `PageRequest.ofSize(2)` over 5 cases gave `content.size = 2`, `hasNext = true`; with `ofSize(1000)`, 5 and `false`.

Captures: none.
