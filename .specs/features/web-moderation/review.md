# Review: web-moderation

Range: commits after 082966b (HEAD 6737c15) plus the uncommitted `plan.md` edit (only the "Review:" header line). No code was changed.

## Verdict

Mostly delivered and correct; two real problems and a few smaller gaps. Every criterion 1-35 has an implementation. `pnpm check` passes (49 files, 403 tests, build ok) and `./gradlew test --tests '*ReportQueue*'` passes. The screens match the captures at 390x844 (light, dark) and sit inside the shell at 1280x800.

## How it was checked

- Request read sentence by sentence (below), then code, then tests.
- Browser (Playwright, as `moderator`, real API data for the open queue, the profile link and the post page). States the data does not have were reached by **stubbing responses in the browser** (`page.route`): empty queue, resolved list, comment case, already-removed cases, 409/429/404 on resolution, 403/409/429 on direct removal. No data in the database or the running app was changed; no real POST was sent. Browser leftovers (`.playwright-mcp/`) deleted.

## Request against what was built

| Request | Result |
| --- | --- |
| "planejar moderation no front" | Queue, resolution, direct removal done |
| Escopo: fila + remoção direta, ban/desban fora | No ban code. OK |
| Ver de comentário: estender a API com postId | `postId` in `ReportCaseResponse`, openapi, test for post/comment/resolved/removed. OK |
| Linha "1 anexo" não mostrar | Not shown. OK |
| Entrada: atalho simples, sem números | Profile link "Fila de moderação", no badge, no count in the tab (seen in browser) |
| Remoção direta: item no menu "Mais opções" | `ModeratorMenu` on post and comment. OK |
| Denúncia aberta de conteúdo removido direto: o caso fica na fila | API unchanged; queue shows "já removido" (stubbed case seen) |
| Lista: mesmo padrão do feed | `useNearEnd` infinite scroll, no "Carregar mais". OK |

## Problems

1. **429 never shows N seconds in a real browser (criteria 15, 25, 32).** `Retry-After` is read from `error.headers`, but the API's CORS config (`packages/api/src/main/kotlin/br/edu/ctforum/security/internal/CorsConfig.kt`) sets no `exposedHeaders`, and the preflight answer has no `Access-Control-Expose-Headers`. The SPA (5173) and API (8080) are cross-origin, so JS cannot read the header. Evidence: with a 429 carrying `Retry-After: 30` (stub, no expose header, same as the real API) the card showed "Muitas ações em pouco tempo. Tente de novo em instantes." and the post dialog the same with `Retry-After: 12`. The unit tests pass only because they build `Headers` by hand. The spec literally says "`Retry-After: 30` -> 'Tente de novo em 30 segundos.'". The same defect already exists for search (AD-078), so it is not new, but this feature promised it. Fix: `exposedHeaders = listOf("Retry-After")` in CorsConfig plus a test, or an approved spec change.
2. **Criterion 22 is only half done.** The plan says "refresh both lists"; the code on `report_already_resolved` uses `refetchType: 'none'` (stale only). Browser: after the 409 the card stayed in Abertas, with the sentence, until the tab was switched. Deliberate (test says so) but it differs from the approved wording and no "Settled mid-build" entry records it (plan says "none").

## Smaller gaps

3. **Tests that would not catch the rule going wrong:**
   - Criterion 16 (changing tab closes the open form): no test. It holds only through `key={status}` on `Queue`; verified by hand in the browser (form count 0 after switching tabs).
   - Criterion 33 (open case stays OPEN after direct removal): no test; true only because nothing touches the case. API unchanged.
   - Criterion 34/35 (widths, `aria-pressed`): only `aria-pressed` is tested; the 1024 px shell is not tested (checked by hand).
   - Criterion 25 test builds a `Retry-After` header by hand, which is what hides problem 1.
   - Criterion 21 test checks the card buttons are disabled; "Ver" (a link) stays enabled, as the spec says buttons only.
4. **Capture differences, minor.** Comment previews are not wrapped in curly quotes as in the capture. The Resolvidas capture shows no "Ver"; the product shows "Ver" (criterion 9 asks for it, so the capture and the criterion disagree and the product follows the criterion). The preview of a resolved removed case is the sentence "Conteúdo removido pela moderação." (API sends no preview), the capture shows the text.
5. **Process:** `plan.md` header says "Review: sent at 6737c15" but is uncommitted. `packages/web/CLAUDE.md` requires a fresh Playwright subagent report in `review.md` before the feature is called delivered; this review is that check, run after the fact.

## Per-rule tests (would they fail if the rule were wrong?)

- Reason 3-300 trimmed (`reasonRules.test.ts`): boundaries 2/3/300/301, spaces only, trim. Yes, fails if wrong.
- Band, chips order and labels, `whenText` open/resolved, outcome badge, empty texts, "já removido", preview sentences (`queueRules.test.ts`): yes.
- Seconds message: singular/plural/missing header covered at unit level; real header delivery not covered (problem 1).
- Who sees "Remover (moderação)" (`removalAccess.test.ts`, `PostPage.test.tsx`): MODERATOR, ADMIN, STUDENT, own content, non-ACTIVE, no `getMe`: yes.
- Resolution payloads DISMISSED / ACTIONED + reason, invalidation, 409/404/403/429 sentences (`resolveCase.test.tsx`): yes; 409 `content_removed` refetch-now and `already_resolved` stale-only asserted.
- Direct removal dialog (`ModeratorMenu.test.tsx`): titles, trimmed reason sent, short reason sends nothing, 409/403/404/429 keep the reason: yes.
- Profile link per role (`router.test.tsx`), `/moderation` 403 for STUDENT (existing `RoleGuard` table): yes.
- API `postId` (`ReportQueueServiceTest`): post, comment, resolved and moderation-removed comment: yes; passes.
- Scroll/next page (`ModerationPage.test.tsx`): next cursor asked, none when null, 429 on a later page keeps cases: yes.

## Verified in the browser (390x844 and 1280x800)

Open queue (real data) matches `moderacao-abertas-light.png`; dark theme ok; Resolvidas matches `moderacao-resolvidas.png` (badges, "resolvida há ..."); empty states match; reason form with error matches `moderacao-motivo-erro.png`; typed reason and form kept on 409/429/404; desktop shows the shell with sidebar and no back arrow; post page shows "Mais opções do post" with the single item "Remover (moderação)", dialog "Remover este post?", short reason blocked with zero requests, 403/409 messages as specified, reason kept. Not checked in the browser: STUDENT view (covered by tests only), comment menu on a real comment (covered by `PostPage.test.tsx`), real success path of a removal (would change data).
