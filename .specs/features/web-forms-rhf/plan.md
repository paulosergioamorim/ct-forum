# Web forms with React Hook Form, the Kubb schemas and Sonner

**Approved**: 2026-12-08 - user: "ok para suposições, pode implementar"
**Settled mid-build:** user: "Coloque um botão de \"X\" no Toast" (every toast has a close button, criterion 6); user, on the build's deviations (criterion 24 the field stops at 300, criterion 30 search keeps its screen state, one multi-edit script in S1): "Ok, estou ciente e concordo"
**Review:** sent at dad557b
**Fix pass:** done - P1 toasts lifted above a modal dialog (the toast layer is a popover that `notify` raises, AD-084; checked in a real browser with a stubbed 403 on a delete), P2 room for the "X" (`pr-12`), P3 the `2` of the search rule comes from the schema, P4 the guard also looks for `300` in reports and moderation and for `.length < 2|3`, P5 tests for the polite live region and the auto dismiss; P6 (test titles with criteria of older plans) left as it was, they predate this feature; the "X" cannot be used while a modal is open (inert), the toast goes away by itself

## Problem

Today every form screen of `packages/web` keeps its fields in several `useState` calls (`NewPostPage` alone holds nine), re-renders the whole form on each keystroke, and checks its own rules with hand-written functions (`validatePost`, `validateComment`, `checkPostEdit`, `checkCommentEdit`, `validReason`, `validate` of the report, `queryOfSubmit`). Those functions repeat limits the API already declares (title 3 to 150, body 10000, comment 5000, reason 3 to 300, details 300, `q` 2 to 100), and Kubb already generates the same limits as `zod/mini` schemas in `src/api/generated/zod` from `openapi.json`. A limit changed in the API reaches the generated schema on `pnpm generate` but never the forms, which keep the old number until someone remembers. AD-067 chose React Hook Form with `zodResolver` and `zod/mini`, but the dependency was never added. The evidence is the code itself (`newPostForm.ts`, `commentForm.ts`, `editRules.ts`, `reasonRules.ts`); the request gives no measurement of slowness.

The same screens also report outcomes in four unrelated ways: a strip above "Publicar", a strip in the composer, a strip in each editor, a card ("Publicado", "Denúncia enviada"), and silence after a comment, an edit or a removal. A user who acts and looks away misses the answer, and each screen writes its own markup (`role="alert"` in nine files).

When this ships, every form field is read by React Hook Form, every limit comes from the schema Kubb generated, the sentences a user reads for a refused field are the same ones as today, and every refusal of the server and every finished action shows as a Sonner toast, while a sentence about one input stays under that input.

## Shape

This reuses the Kubb schemas (`createPostRequestSchema`, `createCommentRequestSchema`, `updatePostRequestSchema`, `updateCommentRequestSchema`, `reportRequestSchema`, `reasonRequestSchema`, `searchPostsQueryQSchema`), the generated mutation hooks and the existing `toProblem` refusals; nothing is duplicated into a new validator. The rules that change an outcome (the limits, the sentence for each refused field, "only what changed is sent", which outcome notifies) run in plain modules in `src/lib` and in each feature, tested without a browser; components only call `useForm` and `notify`.

1. A form field typed by the user -> `useForm` (new) - holds the values uncontrolled, with `mode: 'onSubmit'` so a sentence shows only after "Publicar" or "Salvar" is used, as today.
2. Submit -> `zodResolver` (new) over a form schema derived from the generated one (`z.extend` or `z.pick`, never a restated bound) - hands the issues on.
3. Issues -> `formMessages` in `src/lib` (new) - turns an issue (field and kind: `too_small`, `too_big`, `invalid_type`) into the pt-BR sentence of today; a form passes it as the resolver's `error` option.
4. Valid values -> the feature's request builder (exists: `toRequest`, `sendComment`, `editCache`) - trims, drops a blank body, sends only changed fields.
5. the generated hook (exists) sends the request; a refusal goes to the existing `*Refusal` functions (exists) and the sentence goes to `notify` in `src/lib` (new).
6. out: `notify` (new) calls Sonner; the single `Toaster` (new) sits in `AppShell` (exists) and shows the toast. A field issue (step 3) is not notified: it stays under its field.

```mermaid
flowchart LR
    A["1. field (exists)"] --> B["useForm (new)"]
    B -->|2. submit| C["zodResolver (new) + generated schema (exists)"]
    C -->|3. issues| D["formMessages in src/lib (new)"]
    C -->|4. valid| E["request builder (exists)"]
    E -->|5. mutate| F["generated hook (exists)"]
    F -->|refusal or success| G["*Refusal (exists)"]
    G -->|5. sentence| H["notify in src/lib (new)"]
    H -->|6. toast| I["Toaster in AppShell (new)"]
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | The hand-written validators are removed: `validatePost` and `Errors`, `validateComment` and `TOO_LONG_MESSAGE`, `checkPostEdit` / `checkCommentEdit` (the bounds; "what changed" stays), `validReason`, `validate` of the report, the `< 2` test in `queryOfSubmit`. Who calls them today: `NewPostPage`, `CommentComposer`, `Editors`, `ReportSheet`, `ReasonField` through `CaseCard` and `ModeratorMenu`, `SearchPage`. |
| stored data | nothing to migrate |
| readers | the six forms above; the field sentences they show are unchanged; the refusal strips, the card "Publicado" (`NewPostPage`) and the confirmation "Denúncia enviada" (`ReportSheet`) become toasts, so `NewPostPage.test.tsx` and `ReportSheet.test.tsx` change the claim they prove (AD-082); `VoteBox`, `PostPage`, `ModerationPage`, `CaseCard` and `ModeratorMenu` also move their refusal strips to `notify` |

```mermaid
erDiagram
    OpenApiSpec ||--o{ KubbZodSchema : generates
    KubbZodSchema ||--o{ FormSchema : "extended by"
    FormSchema ||--|| Form : validates
```

New: `FormSchema` (a form's schema derived from a generated one), `formMessages`, `notify` and the `Toaster`. One-way constraints: the dependencies and the conventions (doors 1 to 4).

## Surface

None - nothing consumed outside. No route changes.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. New dependencies | `react-hook-form` and `@hookform/resolvers`, using `zodResolver` from `@hookform/resolvers/zod` with `import * as z from 'zod/mini'` schemas | `useActionState` with a manual `safeParse`: disqualified because it gives no per-field state, dirty tracking or resolver the user asked for (AD-067 already names RHF) |
| 2. Convention: forms use the generated schema | A form schema is `z.extend(generatedSchema, { ... })` or `z.pick(...)`; a bound (`minLength`, `maxLength`, `uuid`, enum) is never written in a form or in a rule module. Recorded in `packages/web/CLAUDE.md` and as AD-081 | Hand-written schemas beside the generated ones: disqualified because that is the drift this feature removes |
| 3. New dependency | `sonner`, mounted once as `<Toaster />` in `src/layouts/AppShell.tsx` | `role="alert"` strips per screen: disqualified because it is the scatter this removes |
| 4. Convention: notifications go through `notify` | `notify.success('Publicado')`, `notify.error(sentence)` from `@/lib/notify`; no screen imports `sonner` or calls `toast`. Recorded in `packages/web/CLAUDE.md` and as AD-082 | calling `toast` from each screen: disqualified because the library could not be swapped and wording would scatter again |

- Nothing else in this change is hard to reverse

## Criteria

### S1: Conventions, notifier and the comment composer (P1)

The dependencies, the sentence mapper, `notify` with its `Toaster` and the rules in `CLAUDE.md` exist, and sending a comment runs on them end to end.

**Acceptance Criteria**

1. The system SHALL declare `react-hook-form`, `@hookform/resolvers` and `sonner` in `packages/web/package.json`, and `packages/web/CLAUDE.md` SHALL state two rules: a form validates with `zodResolver` over a schema from `src/api/generated/zod`, extended or picked and never restated; a screen tells the user an outcome only through `notify` of `src/lib`, never `toast` from `sonner`.
   - a test fails if a file other than `src/lib/notify.ts` and `src/components/ui/Toaster.tsx` imports `sonner`
2. WHEN `formMessages` receives an issue THEN the system SHALL return the sentence for its form and field, in a test with no browser
   - `body` too big in a comment → "No máximo 5000 caracteres."; `body` of 5000 characters → no issue; of 5001 → that sentence
3. WHEN the user types in the comment field THEN the composer SHALL hold the value in React Hook Form with no `useState` for it, and "Enviar" SHALL stay disabled while the text is only blanks
4. WHEN the user sends a text of 5001 characters THEN the composer SHALL show "No máximo 5000 caracteres." under the field and SHALL NOT call `createComment`
5. IF `createComment` is refused THEN the system SHALL show a toast with the sentence `commentRefusal` gives for that status, and no strip in the composer (403 → toast "Você não pode comentar agora.")
6. WHEN `notify.error(sentence)` or `notify.success(sentence)` is called on any route THEN `AppShell` SHALL show one toast with that sentence, announced to assistive technology, and the toast SHALL disappear by itself or when the user uses its "X" close button (`aria-label` "Close toast")
7. WHEN a comment is sent THEN the system SHALL show the toast "Comentário enviado"

### S2: Create post (P1)

`NewPostPage` runs on one `useForm` with a form schema extending `createPostRequestSchema`.

**Acceptance Criteria**

8. WHEN the user uses "Publicar" with no category chosen THEN the page SHALL show "Escolha uma categoria." and SHALL NOT call `createPost`
9. IF the title is "ab" or has 151 characters THEN the page SHALL show "O título precisa de 3 a 150 caracteres." under the title on "Publicar"
   - "  ab  " (blanks around) → refused, since the title is trimmed first; "abc" → accepted; 150 characters → accepted
10. IF the text has 10001 characters THEN the page SHALL show "O texto pode ter no máximo 10000 caracteres." under the text
11. WHEN the text is blank THEN the request SHALL carry no `body`; WHEN attachments are ready THEN it SHALL carry their ids, as today
12. WHILE a file is uploading the page SHALL keep "Publicar" disabled, and the upload rows SHALL stay outside the form values
13. WHEN the form holds a title, a text or a file and the user uses "Cancelar" THEN the page SHALL ask "Descartar este post?", and with nothing typed SHALL leave without asking
14. WHEN the user types in the title THEN no component outside that field SHALL re-render, and the counter "n/150" SHALL still update
15. WHEN `createPost` answers 201 THEN the system SHALL go to `/posts/<id>` and show the toast "Publicado"; the card "Publicado" and "Escrever outro" no longer exist (AD-082)
16. IF `createPost` is refused THEN the system SHALL stay on the form with what was typed and show a toast with the sentence `postRefusal` gives (429 → "Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos."), and no strip above "Publicar"

### S3: Edit a post and a comment (P1)

The two editors run on `useForm` with `updatePostRequestSchema` and `updateCommentRequestSchema`.

**Acceptance Criteria**

17. WHEN the user edits only the title THEN `updatePost` SHALL carry only `title`; only the text → only `body`
18. WHILE nothing differs from the saved values "Salvar" SHALL be disabled
19. IF the post title is under 3 or over 150 characters (trimmed) THEN the editor SHALL show "O título precisa ter de 3 a 150 caracteres." under the title; IF the text is over 10000 → "No máximo 10000 caracteres."
20. IF an edited comment is blank THEN "Salvar" SHALL be disabled; IF it has 5001 characters THEN the editor SHALL show "No máximo 5000 caracteres." under the field
21. IF the API answers `edit_window_closed` or `content_removed` THEN the system SHALL show a toast with the sentence `editFailure` gives ("O prazo de 15 minutos para editar terminou."), and no strip in the editor
22. WHEN an edit is saved THEN the system SHALL show the toast "Post editado" or "Comentário editado"

### S4: Report and removal reason (P1)

The report sheet runs on `reportRequestSchema`, the removal reason on `reasonRequestSchema`.

**Acceptance Criteria**

23. WHEN the user sends a report with no reason chosen THEN the sheet SHALL show the sentence it shows today under the options and SHALL NOT call the API
24. WHEN the user types or pastes in "Detalhes" THEN the field SHALL stop at 300 characters (its `maxLength` comes from the schema, as today), and the schema SHALL still refuse 301 with "No máximo 300 caracteres."; 300 → accepted
25. WHEN a moderator removes a post, a comment or actions a case with a reason of 2 characters (trimmed) THEN the field SHALL show "Informe um motivo com 3 a 300 caracteres." and the removal SHALL NOT be sent
    - "ab" → refused; "abc" → accepted; 300 → accepted; 301 → refused; "  ab  " → refused
26. WHEN `ReasonField` is used by `CaseCard` and `ModeratorMenu` THEN both SHALL read it from one `useForm` each, with no `value` and `onChange` props
27. WHEN `createReport` answers 2xx THEN the sheet SHALL close and the system SHALL show the toast "Denúncia enviada"; the confirmation inside the sheet no longer exists (AD-082)
28. IF a report is refused THEN the sheet SHALL stay open with what was typed and a toast SHALL show the sentence `reportErrorMessage` gives

### S5: Search (P2)

The search field runs on `useForm` with `searchPostsQueryQSchema`; the URL stays the source of `q`.

**Acceptance Criteria**

29. WHEN the user submits a term of 2 to 100 characters (trimmed) THEN the page SHALL put it in `?q=` with history `push`, as today
30. IF the term has under 2 characters (trimmed) THEN the page SHALL write it to `?q=` and show the screen state "Mais uma letra" with "A busca precisa de 2 a 100 caracteres." and call no API, as AD-078 says today (a screen state, not a field error); "a" → that state; "ab" → searched. The 2 and the 100 come from `searchPostsQueryQSchema`
31. WHEN the page opens with `?q=abc` THEN the field SHALL show "abc"

### S6: The rest of the actions notify (P1)

Every remaining refusal strip and silent success moves to `notify`.

**Acceptance Criteria**

32. WHEN a moderator removes a post or a comment, or resolves a case, THEN the system SHALL show a toast: "Post removido", "Comentário removido" or "Caso resolvido"
33. IF a moderation action, a delete or a vote is refused THEN the system SHALL show a toast with the sentence it shows today, and no `role="alert"` strip; a 429 SHALL still say the seconds of `Retry-After` (AD-080)
34. WHEN a vote is registered THEN the system SHALL NOT show a toast, only a refusal does
35. WHEN a post or a comment is deleted by its author THEN the system SHALL show the toast "Post apagado" or "Comentário apagado"
36. WHILE a query fails to load a screen (`QueryState`) the screen SHALL keep showing its error state in place, not a toast

### S7: Nothing left behind (P1)

**Acceptance Criteria**

37. The system SHALL contain no `validatePost`, `validateComment`, `checkPostEdit`, `checkCommentEdit`, `validReason` or numeric bound (`150`, `10000`, `5000`, `300`) for a field a generated schema covers, in a form or a rule module; the tests of each removed rule SHALL be moved to the schema and `formMessages`, proving the same claims
38. WHEN `pnpm check` runs THEN generate, `biome ci`, `tsc`, `fallow architecture`, the tests and the build SHALL pass
39. The system SHALL contain no new `useEffect` in any form or in the notifier (CLAUDE.md rule)

## Out of scope

| Excluded | Why |
| --- | --- |
| Changing a field sentence, a layout or a limit the user sees | the request is about structure, validation source and notifier, not field copy |
| Validating the server problem fields (`problem.errors`) into the fields | no screen does it today; a new capability |
| Upload rows and attachments as form fields | upload progress and abort are not form values; ids are joined on submit |
| Load errors of a screen (`QueryState`, `Loading`) | they are the state of a screen, not an outcome of an action; they stay in place (criterion 36) |
| Toasts for notifications of other users (mentions, bell) | those are content of the notification list, not a reply to the user's action |
| The Keycloak login theme | no form |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Error sentences | Keep today's pt-BR sentences, mapped from the schema issue | user: "Manter as frases atuais" | y |
| Search is included | Included, as S5 | user: "Entra" | y |
| Sonner scope | Everything except field errors, in this plan as S1 and S6 | user: "Tudo, exceto erros de campo", "Mesma feature, fatia S6" | y |
| Cards | "Publicado" and "Denúncia enviada" become toasts | user: "Os dois viram toast" (AD-082) | y |
| When a sentence shows | `mode: 'onSubmit'`, re-validating on change after a try, as `tried` does today | keeps the screens' behaviour | n |
| Trim | The title and the reason are trimmed before the schema reads them (`setValueAs`); the comment and the text are not | matches `toRequest`, `validReason`, `canSend` today | n |
| Success wording | "Publicado", "Comentário enviado", "Post editado", "Comentário editado", "Denúncia enviada", "Post removido", "Comentário removido", "Caso resolvido", "Post apagado", "Comentário apagado" | the user gave only the two card names; the rest follow the same short style | n |
| A vote that works is silent | Only a refused vote notifies | a toast per click on an arrow is noise; the score already changes | n |
| Toast placement and time | Sonner defaults (about 4 seconds, restyled with the theme tokens, no colour literals), placed so it does not cover the sticky "Publicar" bar on a phone | layout is the builder's call, held to AD-069 | n |
| Slice tests | Browser steps are done by a fresh subagent with the Playwright MCP per `packages/web/CLAUDE.md` | rule of the package | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| Prototype `Novo`: after publishing, the card "Publicado" with "Ver o post" and "Escrever outro" (AD-073) | the post page with the toast "Publicado"; no "Escrever outro" | y - AD-082 |
| Prototype report sheet: "Denúncia enviada" inside the sheet | the sheet closes and the toast "Denúncia enviada" shows | y - AD-082 |

## Sources

- `.specs/features/web-forms-rhf/request.md` - binding - the request and its follow-up on Sonner
- AD-067 - binding - React Hook Form with `zodResolver` and `zod/mini`
- AD-068 - binding - the prototype is the source; departures are AD-082
- AD-069, AD-074 - binding - tokens, folders, `src/lib` for shared rules
- AD-081, AD-082 - binding - this feature's conventions
