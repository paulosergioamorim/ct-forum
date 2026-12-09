# Request: api-unified-cursor

The user's message, verbatim (2026-12-08):

> commita as mudanças e corrige o próximo smell (2)

"Smell (2)" is item 2 of "Maiores cortes de LOC" in the review of the API saved in ai-memory (`notes/api-code-smells-2026-12-08.md`), which the user had read in this conversation:

> Três implementações de cursor. `FeedCursor` (4 pares encode/decode), `ReportCursor` e `IdCursor`/`IdCursorImpl` repetem o mesmo base64url, o mesmo `UUID_PATTERN` e o mesmo `invalid()`. Os cursores `hot` e `search` são idênticos, mudando só o prefixo. Um único `Cursor.encode(vararg parts)` / `decode(cursor, shape)` em `shared` cobre os três.

The first half ("commita as mudanças") is done: commit 01bc3c8.

Captures: none.
