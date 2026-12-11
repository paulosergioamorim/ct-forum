# Review: profile

Range: commits after 8562a20 up to b23e374, nothing uncommitted.

## Verdict

The feature is built and works. The API behaves as the plan says and every criterion 1-26 has a test that runs. The web slices work in the browser. Nothing is broken, and the gaps are not blocking. Two points depart from the capture or the criteria (F1, F2). Three criteria have tests that would not catch their rule being wrong (F4, F5, F6). Fix pass recommended, no blocker.

## What was run

- API: `./gradlew test --rerun`: BUILD SUCCESSFUL (4m53s), no failure.
- Web: `pnpm check` (generate, biome, tsc, fallow, vitest, vite build): exit 0. `git status` clean afterwards.
- Browser (Playwright, SPA at :5173, real API, user `student`). Stubs of the response in the browser (`page.route`) were used where the data had no such state; nothing was sent to the API's write routes and no data was changed:
  - `PATCH /me` stubbed for 409 `nickname_taken`, 400 `html_not_allowed` and a 200 echo (the "saved" state).
  - `GET /users/:id` stubbed for a user with no about or bio (own and other), with a photo, 404, 500 and a slow answer.
  - `GET /me` stubbed with an `avatarUrl` (shell photo, "Remover foto").
  - The real photo upload to the storage was not run in the browser (it would write an avatar for a dev user). It is covered by `AvatarServiceTest`/`AvatarControllerTest` against RustFS, and `canvas` re-encoding is only covered by pure functions in vitest (F7).
- Sizes: 390 and 1280. No horizontal scroll on `/profile`, `/users/:id` or the feed at either size (scrollWidth equals the viewport).

## Request, sentence by sentence

- "atualização de perfil" (edit profile): done, `/profile` edits nickname, course, about, bio, photo.
- Round 1, 1 (public profile `GET /users/{id}`, `/users/:id`, nickname, course, about, bio, photo, join date): done.
- Round 1, 2 (photo in profile, shell, posts, comments, feed): done. Photo shown in all five places (feed, post, comment, search, notification) by `Avatar`, plus the shell item (checked with a stubbed `/me`: 1 `img` in the Perfil item).
- Round 1, 3 (AVATAR attachment, one per user, previous goes to `purge_at`): done (V37, unique partial index, `useAsAvatar` under owner lock).
- Round 1, 5 (JPEG/PNG/WebP, 2 MB, front crops square, 512 px, strips EXIF; initials; removable): done in `avatarImage.ts` (but see F3).
- Round 1, 6 and 7 (about 160 plain, bio 5000 Markdown, empty clears, omitted/null leaves): done and tested (criteria 1-7).
- Round 1, 8 (banned cannot edit; LGPD export and erasure include bio, about, photo): done; erasure test is indirect (F6).
- Round 2 A1 (url inside the author, no 302 route), B (all `AuthorResponse`), C1-C4 (404, banned visible without mark, any signed-in user, only what exists plus an invitation on one's own): done, except the invitation wording per field (F2).
- Round 3 (attachment independent module, `/profile` edit and `/users/:id` public, photo and nickname link): done. `attachment` depends on `shared` only; `content`, `profile` (uses `AttachmentService`), `account` list it.

## Findings

### F1 (medium) `/profile` departs from the capture: no own top bar, photo block above Apelido

Criterion 34 says "as in `perfil-light.png`", with the new fields "below the course: the photo block, 'Sobre você' and 'Bio (Markdown)'". Evidence (390 px screenshot against `captures/perfil-light.png`):
- the capture's phone screen has its own bar (back arrow, "Perfil", theme button); the build shows the shell header ("CT Fórum", bell) and an `h1` "Perfil" (`pages/Profile.tsx`; the route has no `ownHeader`);
- the photo block ("Trocar foto" / "Remover foto") is placed above "Apelido", not below the course;
- the role chips are all one colour (the capture colours STUDENT, MODERATOR, ADMIN differently); "Atalhos" has no "Administração" link, as AD-079 allowed for counts only.
The card content, error and saved states otherwise match (`Esse apelido já está em uso (nickname_taken).` and `Perfil atualizado.` look as captured). No AD records the departure.

### F2 (low) Invitation is one line, not one per empty field

Criterion 29: "for each of `about` and `bio` that is empty, a line 'Conte algo sobre você.'". `PublicProfile.tsx` shows a single line whenever either is empty (`invitesToFill`). With both empty (stubbed, own id) there is one line, where the criterion asks for two. The test (`PublicProfile.test.tsx`, "criterion 29") only checks that one link to `/profile` exists, so it would pass either way.

### F3 (low) A transparent PNG or WebP photo becomes black

`prepareAvatar` draws on a canvas and encodes JPEG with no background fill; JPEG has no alpha, so transparent pixels turn black. The plan chose JPEG on purpose, but not this effect. No test, since vitest has no canvas. Fix: paint the canvas white (or the card colour) before `drawImage`.

### F4 (medium, test) Criterion 31 is tested in one of five places

Links from authors to `/users/:id` are asserted only in `SearchPage.test.tsx` and the `AuthorLink` unit test. Nothing asserts them in `PostCard`, `PostPage`, `CommentItem` or `NotificationCard`, so removing the link there would pass the suite. In the browser the feed links work (photo and nickname go to `/users/<id>`, the card as a whole still goes to the post).

### F5 (medium, test) Criterion 20 (429 shares the upload tokens) is not tested as a behaviour

`RateLimitActionsTest` only counts routes (8 counted, the avatar confirm and delete on the free list). No test sends `POST /me/avatar` past the limit, nor mixes it with `POST /attachments`. If the route were mapped to a different action (say `WRITE`), the count test still passes. The mapping in `RateLimitRoutesImpl` is right (`RateLimitAction.UPLOAD`).

### F6 (low, test) Criterion 10 erasure and criterion 21 export are tested indirectly

- Export: `ExportServiceTest` checks `about` and `bio`; the avatar is checked only through `AttachmentService.exportOf`, not through the export document. Criterion 21's "download url valid for 5 minutes" on the avatar is asserted as "url not null".
- Erasure: no test asserts `about`/`bio` are gone after `erase`. It holds because the profile row is deleted and replaced by the pseudonym row, but nothing would fail if it changed.
- Criterion 25 (deleted account author has no avatar) and criterion 24 for comments have no avatar-specific test (the other four lists have updated counts).

### F7 (low, test) Criterion 32 and the photo path of 39 and 43 are weakly covered

- `AppShell.test.tsx` asserts the initial and "no img without a photo"; nothing asserts the photo is shown when `avatarUrl` exists (I checked this in the browser with a stub: works).
- Criterion 39 (a 4000x3000 JPEG with GPS becomes 512x512 with no EXIF) has no test of `prepareAvatar` output; only `middleSquare`, type refusal and the size constant are tested. `ProfileEditor.test.tsx` mocks `prepareAvatar`.
- Criterion 43 (cache refreshed after save without a reload) is not asserted; the code invalidates `/api/v1/me` and `/api/v1/users/:id` and that works in the editor flows I ran, but only against a stub that does not change the server.
- Criterion 33 (no horizontal scroll) has no test; checked in the browser at 390 and 1280: ok.

### F8 (low) Photo link has no accessible name

`AuthorLink` wraps the photo link around `Avatar`, which is `aria-hidden`; the link has no text and no `aria-label` (feed: first `a[href^="/users/"]` has no label, its text content is only the initial). Screen readers get an unnamed link next to the named nickname link. The axe test does not render a card with an author.

### F9 (info) Unit differences, no action required

- `@Size(max = 160)` counts UTF-16 units while the DB `CHECK` counts code points, so 81 emoji in `about` are refused by the API although the table would take them. Stricter, not wrong.
- Presigned image urls last 5 minutes; a screen kept open and re-rendered from cache after that can show a broken image until the query refetches. Not in the criteria.

## Rule-by-rule: would the test fail if the rule were wrong?

| Criteria | Test | Fails if wrong? |
| --- | --- | --- |
| 1-4, 6, 7 | `MeControllerTest` (trim, 160/161, newline, 5000/5001, `html_not_allowed`, `image_not_allowed`, code ok, clear/omit/null, none = 400) | Yes, boundaries are asserted on both sides |
| 3 (table and autolink stored as sent) | `MeControllerTest` "criterion 3" | Yes for the stored text |
| 5 mention in bio | `MeControllerTest` counts notifications for an existing nickname | Yes |
| 8, 9 | `UserControllerTest` (banned has the same fields, no ban mark; unknown and pseudonym 404) | Yes |
| 10 | `ExportServiceTest` (about, bio); erasure not asserted | Export yes, erasure no (F6) |
| 11, 12 | existing attachment tests moved; `ModularityTest`/`ContractArchitectureTest` | Yes (module rules generic) |
| 13, 14 | `AvatarServiceTest` (three types at exactly 2 MiB, gif, pdf, 2 MiB+1) and controller 422 | Yes |
| 15, 16, 17 | `AvatarServiceTest` (previous discarded with `purge_at`, 404/409/422 and row `DISCARDED`, delete idempotent) | Yes |
| 18 | two confirmations at once, one in use | Yes (unique index or lock) |
| 19 | `AvatarControllerTest` three routes 403; code asserted on confirm only | Yes for status |
| 20 | route count only | No (F5) |
| 21, 22 | export lists the avatar; erase discards; cleanup keeps the avatar and quota exactly full of videos still accepts | Yes for 22; 21 partly |
| 23 | `AuthorAvatarControllerTest` (post, feed, search, comment, notification; with and without) | Yes |
| 24 | statement counts +1 in feed (new, top, hot), search, notifications | Yes; comments not counted |
| 26 | controller test (`/me` and `/users` with and without) | Yes |
| 27-30 | `PublicProfile.test`, `UserPage.test` (loading, 404, non-id, other error) | Yes, except the per-field invitation (F2) |
| 31 | search card only | No for four places (F4) |
| 32 | initial only | Photo case not tested (F7) |
| 34-38, 40-42 | `ProfileEditor.test`, `profileForm.test` | Yes; wording and bounds asserted |
| 39 | mocks `prepareAvatar`; pure helpers tested | Re-encoding not tested (F7) |
| 43, 44 | none | No (F7), checked in browser |

## Plan hygiene

AD-094 to AD-099 are in `STATE.md`, the accepted risk is in `ROADMAP.md` under "Adiado", `packages/api/CLAUDE.md` and `openapi.json` are updated. `plan.md` header still says "Review: sent at edde9e7".
