# Review: web-create-post

Reviewed commits after 885416d (f7759d0, 3f5cea6, 2a29116, a9ddfa1) against request.md, plan.md and captures/. Code not changed. `pnpm check` passes (38 files, 280 tests, build ok).

## Verdict

The feature is implemented as planned and works end to end. All 28 criteria pass in the running app. No blocker. Findings are minor: a few rules have no test that would catch a regression, and there are small visual or edge differences.

## How it was checked

- Browser (Playwright) as student at 390 px and 1280 px, real API and real object storage for uploads and one real post ("Revisão de teste de feature", 5 attachments, category Cálculo, in the dev database).
- Stubbed in the browser (route fulfill, no data changed): the first two `createPost` answers (429, 422 `attachment_not_usable`), a `createPost` 201 for the invalidation check, `listCategories` 500, `listCategories` with one closed category (Avisos with an unknown course), `requestAttachmentUpload` 422/422/429, and the storage PUT aborted.
- Real 429 also reached: after my posts, `createPost` answered the real rate limit and the screen showed the exact sentence.
- Sample files were created in .playwright-mcp and deleted; my screenshots/logs were deleted too.

## Request ("ok, agora faça a feat de criar post")

Built: the `/new` screen replaces the placeholder, publishes with category, title, text, up to 5 files with progress, metadata removal, "Publicado" card. This matches the plan; nothing the request implies is missing.

## Criteria

| # | Result | Evidence |
| --- | --- | --- |
| 1 | pass | 390 px light and dark match novo-light/novo-dark (header, chips, placeholders, counters, note, buttons); title "Criar post · Fórum"; categories 500 stub showed the error text and "Tentar novamente" |
| 2 | pass | Cálculo pressed, then Computação: only Computação had aria-pressed=true |
| 3 | pass | counters 31/150 and 17/10000 while typing |
| 4 | pass | request body was `{"title":"Revisão de teste de feature","body":"texto **negrito**","attachmentIds":[...]}` for input with surrounding spaces; boundaries covered by unit tests |
| 5 | pass | empty Publicar showed both sentences, matches novo-erros (layout equal) |
| 6 | pass (unit only) | `validatePost` 10000/10001 test; not driven in browser |
| 7 | pass | card "Publicado / title / em Cálculo · 5 anexo(s) / Ver o post / Escrever outro" matches novo-publicado; with a 201 stub, going back to the feed triggered a GET `/api/v1/posts?sort=new&limit=20` |
| 8 | pass | "Ver o post" opened /posts/<id>, which listed the 5 attachments; "Escrever outro" covered by test |
| 9 | pass | stub and the real API both gave "Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos."; title kept |
| 10 | pass | 422 sentence seen; 400/403/404 mapping covered by unit test |
| 11 | pass (test only) | disabled while `isPending`; not observable in browser (answers too fast) |
| 12 | pass | stub with one closed category: only "Avisos" disabled for the student; unit test covers staff and null course |
| 13 | pass | dialog "Descartar este post?" with Voltar/Descartar; Escape closed it and kept "abc"; close button + Descartar went to / |
| 14 | pass with note | 390 px: own header and bar, no shell; 1280 px: shell kept, form 695 px wide; all visible controls >= 44 px. Note 1 below |
| 15 | pass | multi-file picker, rows with name and size, accept list in code |
| 16 | pass | POST /attachments with fileName/contentType/size, PUT, confirm, badge "enviado" |
| 17 | pass | seen in browser: attachment_too_large, attachment_quota_exceeded, 429, aborted PUT ("Falha no envio..."), unreadable image; other rows kept going. 422 type/mismatch and 409 by unit test |
| 18 | pass | removing a row updated 3/5 to 2/5; abort by test |
| 19 | pass | 5 rows -> button disabled "Limite de 5 anexos atingido"; pick of 4 with 3 free kept the first fits |
| 20 | pass | second mp4 not listed, "Só 1 vídeo por post." shown |
| 21 | pass | attachmentIds in list order; error rows excluded by test; card counts sent ones |
| 22 | pass | stub 422 attachment_not_usable showed the sentence, form kept |
| 23 | pass | notice text visible |
| 24 | pass | JPEG with GPS + comment + orientation 6 (362 B): declared size 327 B; the post page shows 327 B, so the stored object is the cleaned one (the server checks size on confirm) |
| 25 | pass (unit only) | PNG test compares the exact output bytes |
| 26 | pass (unit only) | WebP test checks flags, chunks and RIFF size |
| 27 | pass | PDF/mp4 uploaded unchanged (15 B stays 15 B) |
| 28 | pass | text file named .jpg: row "erro" + "Não foi possível ler a imagem para remover a localização.", no request to /attachments |

## Tests: would they fail if the rule were wrong?

Would fail: 3, 4 (trim/length/blank body), 5, 6, 9, 10, 12, 13 (empty vs dirty, Voltar, file only), 19, 20, 21 (order, error row left out, disabled while sending), 22, 24, 25, 26, 27, 28 (strong: exact output bytes).

Weak or missing:
- 1: only the title field and a chip are asserted; placeholders, "Carregando…", error + "Tentar novamente", the Markdown note and the page title have no test.
- 7: no test that the post lists are invalidated (the keys `POSTS`/`CATEGORY_POSTS` are string URLs; if the generated key changed, nothing would fail).
- 8: "Ver o post" is tested; fine.
- 11: tests a mock `isPending`, not the real double-click guard.
- 13: Escape is simulated by a synthetic `close` event, so it does not prove the real Escape key.
- 14: no test (layout, 44 px, 72ch); only a visual check.
- 18: counter and abort tested; "abort when the row is not yet requesting" not covered.
- 19: "rows with erro count toward 5" has no test.
- 21: card counting only sent files is checked (2 anexo(s)); good.

## Problems

1. (minor, visual) Desktop: the sticky "Cancelar/Publicar" bar is wider than the 72ch form column on the right (bar ends at x=983, content at x=959), so it looks misaligned at 1280 px. The plan only requires the shell to stay.
2. (minor, visual) On 390 px the 429 message sits inside the sticky bar above the buttons. novo-limite.png draws it in the page flow above the bar and clipped by it. The plan says "above Publicar", which holds; the difference is not recorded as a departure.
3. (minor, edge) Remove during the short gap after `requestAttachmentUpload` answers and before the `PUT` starts: the abort listener is added only when `put` starts, so an already-aborted signal is not seen and the bytes are still sent (never confirmed, so the cleanup deletes them). Also in-flight uploads are not aborted when the form unmounts ("Escrever outro" / leaving the page).
4. (minor) The row shows the size of the original file (362 B) while the cleaned image sent is 327 B (what the Post screen later shows). Harmless but inconsistent.
5. (minor) `isDirty` ignores whitespace-only title/text, so a form with only spaces closes without asking; consistent with the plan wording "holds a title, a text".
6. (test gaps) See the list above; none changes behaviour today.

## Not verified

- 6, 25, 26 and the 400/403/404 sentences only by unit tests (a 10001-character browser run and real PNG/WebP files were not made).
- Real double-click race of criterion 11.
