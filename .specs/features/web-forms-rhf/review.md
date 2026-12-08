# Review: web-forms-rhf

Scope: commits 9a3cb7c..dad557b after 25d3b14, plus the uncommitted edit to plan.md (header notes only).
Method: read request, plan and diff; `pnpm check` (exit 0, 53 files, 415 tests, build ok); drove the running app with Playwright at 390 px and 1280 px as student and as moderator. Server answers that the data does not have (429, 403, 409, 201, edit window closed) were stubbed with Playwright route interception; nothing was written to the real data. For "own post" the GET of a post was rewritten in the browser to show the student as author. Throwaway state only: browser storage/cookies were cleared to switch to moderator. The `.playwright-mcp/` folder (tool output) now exists untracked in the repo root; it is not part of the work.

## Re-check after the fixes (df80f8a, 596ef5f, cc4419e, a7102d7)

`pnpm check` exit 0 (55 files, 421 tests, build ok). A fresh subagent drove the app with Playwright at 390 px and 1280 px (report sheet with a stubbed 409, owner delete dialog with a stubbed 403, vote with a stubbed 429, three open/close cycles). The e2e specs in `packages/web/e2e/toasts.spec.ts` (`pnpm e2e`, by hand against the local stack) repeat the checks and fail with the fix turned off.

| Problem | Now |
| ------- | --- |
| P1 toasts invisible in a modal | Fixed in two steps. df80f8a put the toasts in a popover above the dialog (visible, but not clickable). 596ef5f moves the layer inside the open dialog (`carryToastsInto`) and back when it closes: readable, hit-testable, X closes it, the dialog stays open, no `removeChild` error. |
| P2 X covers the text | Fixed (`pr-12`): at 390 px the longest line ends 31 px before the X. |
| P3 literal `2` in the search rule | Fixed: read from the schema (`limits.min`). |
| P4 narrow guard | Fixed: `formBounds.test.ts` also looks for `.length < 2/3` and `300` in moderation and reports. |
| P5 toast behaviour not proven | Covered by the e2e: announced (`aria-live="polite"`), goes away by itself, closes with the X. |
| P6 test titles with old criterion numbers | Open, by decision: names only, no behaviour change. |
| Vote 429 without seconds (noted at criterion 33) | Fixed (cc4419e): "Tente de novo em N segundos", shared with search and the moderation queue in `lib/rateLimit.ts`. |

New verdict: PASS, with P6 open.

## Verdict (first review): FAIL (two real defects, otherwise the request is met)

What the request asked is built: react-hook-form + zodResolver on every form (new post, comment composer, both editors, report sheet, removal reason in two places, search), forms derive from Kubb schemas with `z.pick`/`z.extend`, no hand-written validators left, the convention is in `packages/web/CLAUDE.md` (and AD-081/082), Sonner is the general notifier through `notify`. Problems are in how toasts behave on screen.

## Problems

### P1 (high). Toasts are invisible while a modal dialog is open (criteria 21, 28, 33, and delete/removal refusals)
`ReportSheet` and `ConfirmDialog` use `<dialog>.showModal()` (top layer). The `Toaster` lives in `AppShell`, below the dialog in the top layer, so the toast is rendered behind the backdrop.
Evidence (phone and desktop): report sheet open, stubbed 409 `already_reported` -> the toast text "Você já denunciou isto." is in the DOM but `document.elementFromPoint` at the toast's centre returns the dialog's textarea (`inToast=false`); screenshots `/tmp/claude-1000/s/386900409750/scratchpad/report-phone.png` and `report-desktop.png` show no toast. Same for the owner delete `ConfirmDialog` (stubbed 403 `edit_window_closed`: toast in DOM, `inToast=false inDialog=true`). `ModeratorMenu` removal uses the same `ConfirmDialog`, so the same applies (inferred from the shared component, not driven).
Effect: the refusal strips were removed and the only feedback for a refused report, delete or direct removal is a toast the user cannot see; the dialog just stays open with no message. Criterion 28 ("the sheet stays open ... a toast SHALL show the sentence") is met in the DOM, not for the user.
Why tests missed it: ReportSheet/OwnerMenu/CaseCard tests mock `notify` and jsdom has no top layer.

### P2 (medium). Close button covers the end of the toast text (criterion 6, mid-build "X" request)
`Toaster.tsx` places the X absolutely at `right-2`, 32 px wide, but the toast only has `px-3.5`. At 390 px the 429 sentence reads "Você publicou 3 posts em pouco tem" with the X over "po"; the comment 429 toast loses "." / the end of "tempo." (screenshots `new-phone.png`, `post-phone.png` in the scratchpad dir, and the viewport shots taken during the run). Needs right padding of about 44 px.

### P3 (low). Literal `2` left in the search rule (criteria 30, 37)
`searchRules.ts:20`: `q.length < 2 ? 'Mais uma letra' : ...`. The plan says the 2 and the 100 come from `searchPostsQueryQSchema` and that the `< 2` test is removed. It is the only copy of a limit left outside the schema.

### P4 (low). Criterion 37's guard is narrower than the criterion
`formBounds.test.ts` only looks for `150|5000|10000` and the five function names. The plan also lists `300`, and the 2/3/100 of other limits; P3 slipped through for that reason. The test would not fail if a literal 300 or `< 2` were reintroduced.

### P5 (low). Criterion 6 is only partly proven by tests
`AppShell.test.tsx` proves the toast shows and that the X closes it. Nothing asserts "disappears by itself" or "announced to assistive technology". I checked in the browser: the Sonner region has `aria-live="polite"`, the toast went away on its own (about 4 s) and by the X. So the behaviour is right; the test is what is missing.

### P6 (info). Test titles use criterion numbers of older plans
e.g. `CommentComposer.test.tsx` "criterion 18/19", `NewPostPage.test.tsx` "criterion 1..23", `VoteBox.test.tsx` "criterion 16/17" mean the criteria of web-create-post/web-feed-post, not this plan. Makes the claim-to-criterion mapping unreliable.

## Criteria (pass/fail with evidence)

Browser = driven as a user at 390 and 1280 (stubs where noted).

| # | Result | Evidence |
|---|---|---|
| 1 | PASS | package.json has the three deps; CLAUDE.md has both rules; `notify.test.ts` lists importers of `sonner` and would fail on a third one (it checks `from 'sonner'` text of every non-test file) |
| 2 | PASS | `formMessages.test.ts` 5000 ok / 5001 sentence from `issue.maximum`; would fail if the limit or mapping were wrong. Field isolation test present |
| 3 | PASS | composer uses `register`, `useWatch` only for the disabled state; blanks -> "Enviar" disabled (browser) |
| 4 | PASS | 5001 chars -> "No máximo 5000 caracteres." under the field, 0 POSTs (browser); 5000 clears it |
| 5 | PASS (see P1 for dialogs; composer has none) | stubbed 403 -> toast "Você não pode comentar agora.", no `role=alert` strip, text kept |
| 6 | PASS with P2 | toast appears on any route, X (`aria-label` "Close toast") closes, auto-dismiss, `aria-live=polite`; X overlaps text (P2) |
| 7 | PASS | stubbed 201 -> toast "Comentário enviado", field cleared |
| 8 | PASS | empty submit -> "Escolha uma categoria." and no POST |
| 9 | PASS | "ab", "  ab  ", 151 -> "O título precisa de 3 a 150 caracteres."; 150 and "abc" accepted; `newPostForm.test.ts` covers all four and would fail on a wrong bound or missing trim |
| 10 | PASS | 10001 -> "O texto pode ter no máximo 10000 caracteres." |
| 11 | PASS | blank text -> request body `{"title":"abc"}`; ids path covered by `toRequest` test and page test (uploads not driven in browser) |
| 12 | PASS (unit only) | `disabled={create.isPending \|\| uploading}`, upload rows in `useState`, not in form values; not driven in browser |
| 13 | PASS | typed title + Cancelar -> "Descartar este post?"; empty form -> goes to `/` with no dialog |
| 14 | PASS | `useWatch` only inside `Counter`; page test asserts the form component is not re-rendered while typing; counter updated 5/150 in browser. The test uses a mock `listed` call on the categories hook as the render probe; it would fail if the form re-rendered |
| 15 | PASS | stubbed 201 -> URL `/posts/<id>`, toast "Publicado" survived navigation, no "Escrever outro" |
| 16 | PASS (mobile layout: P2) | stubbed 429 -> stays on form with the typed title, toast "Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos.", no strip; toast sits above the sticky bar |
| 17 | PASS | title only -> `{"title":"Título só"}`; body only -> `{"body":"Só texto novo"}` (browser, stubbed PATCH) |
| 18 | PASS | "Salvar" disabled when untouched (post and comment) |
| 19 | PASS | "ab" and 151 -> "O título precisa ter de 3 a 150 caracteres."; body 10001 -> "No máximo 10000 caracteres."; no PATCH sent |
| 20 | PASS | blank comment -> disabled; 5001 -> "No máximo 5000 caracteres." under the field, no PATCH |
| 21 | FAIL for the dialog path (P1); PASS for the editor | editor: stubbed 403 `edit_window_closed` -> toast "O prazo de 15 minutos para editar terminou.", no strip. Delete in a dialog: toast not visible |
| 22 | PASS | stubbed 200 -> toast "Post editado" (comment edit success not driven; unit test calls `notify.success('Comentário editado')`) |
| 23 | PASS | report with no reason -> "Escolha um motivo para enviar.", 0 calls |
| 24 | PASS with note | resolver refuses 301 with "No máximo 300 caracteres." (unit test), 300 accepted; the textarea has `maxLength=300`, so in the UI 301 cannot be typed and the sentence never shows. The plan header records the user's agreement to this deviation |
| 25 | PASS | moderator, removal reason: "ab" and "  ab  " -> "Informe um motivo com 3 a 300 caracteres." and no request; "abc", 300 sent; 301 refused. `reasonRules.test.ts` covers the same and would fail on a wrong bound |
| 26 | PASS | `ReasonField` takes `field` and `message`; `CaseCard` and `ModeratorMenu` each own a `useForm`; no `value`/`onChange` |
| 27 | PASS | stubbed 201 -> sheet closes, toast "Denúncia enviada" |
| 28 | FAIL for the user (P1) | stubbed 409 -> sheet stays open with details kept (300 chars) and the body sent, toast in DOM with "Você já denunciou isto.", but covered by the modal |
| 29 | PASS | "  ab  " -> `?q=ab`, API called |
| 30 | PASS with P3 | "a" -> `?q=a`, "Mais uma letra" and "A busca precisa de 2 a 100 caracteres.", no API call; the sentence reads limits from the schema, the `< 2` for the title is a literal |
| 31 | PASS | `/search?q=abc` -> field shows "abc"; `maxlength` 100 |
| 32 | PASS | moderator queue: stubbed 204 -> toast "Caso resolvido". Post/comment removal toasts only unit-tested ("Post removido", "Comentário removido") |
| 33 | PASS for vote and queue; FAIL where a dialog is open (P1) | vote 429 -> toast, no `role=alert`; queue 429 with `Retry-After: 9` -> "Tente de novo em 9 segundos." The vote 429 sentence has no seconds, as before the change |
| 34 | PASS | `VoteBox.test` "a vote that works shows no toast"; the success callback is a no-op |
| 35 | PASS (unit only) | `useEdits.remove` calls `notify.success('Post apagado'/'Comentário apagado')`; delete success not driven |
| 36 | PASS | `QueryState` and the list "carregar mais" alerts keep their in-place `role=alert` (remaining `role=alert` are field errors and load errors) |
| 37 | PASS with P3/P4 | no `validatePost`... left; no 150/5000/10000 literal; `q.length < 2` remains |
| 38 | PASS | `pnpm check` exit 0 (415 tests, build ok) |
| 39 | PASS | `grep useEffect` over non-test source: only the approved one in `RequireLogin.tsx` |

## Request, sentence by sentence
1. "não está usando react-hook-form / vários useState": fixed. `NewPostPage` has one `useForm`; remaining `useState` are for upload rows, the confirm dialog and a video notice, none a field value.
2. "criou uma função de validação ... apesar de eu estar usando o kubb": fixed; forms use `z.pick`/`z.extend` over generated schemas and read limits from them (`lengthLimitsOf`), with the sentences kept in `sentencesOf`. Left over: P3.
3. "integrar ... com plugin do zod (zod/mini) no frontend todo": all six form screens covered.
4. "inclua essa convenção no CLAUDE.md do frontend": done.
5. Follow-up "sonner como notificador geral": done through `notify`; blocked in practice inside modals (P1).
6. "Coloque um botão de X no Toast": present and working, but overlaps text (P2).

## Suggested fixes (not applied)
- P1: render toasts inside the open dialog, or mount the Toaster in the top layer (e.g. a popover) or show the dialog-origin refusals as a field-level sentence in the dialog.
- P2: add right padding to the toast class.
- P3/P4: take the "Mais uma letra" decision from the schema issue (`too_small`) and widen the bounds guard test to `300`, `100` and `< 2`.
