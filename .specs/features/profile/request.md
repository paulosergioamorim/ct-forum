# Request: profile

## Original request (2026-12-08)

The exact text was not kept. ai-memory stores only the opening of the prompt, truncated:

> /grilling vamos desenvover a atualização de perfil, mas também vou pedir um incremento, adicionar fotos de…

The grilling note `notes/web-profile-grilling-open-questions.md` (ai-memory) summarises the rest. It is a paraphrase, not the user's words: develop profile update (ROADMAP Fase 4) and add a profile photo, a `bio` field in Markdown (like the GitHub README) and an `about` field (plain-text summary), both editable.

## Grilling round 1 (questions in the note above, answered 2026-12-11)

User, verbatim:

```
1 ok
2 perfil, shell, posts, comentários e feed
3 ok
4 ok
5 ok
6 ok
7 ok
8 ok
```

Question 9 (shape of the plan) was not answered. "ok" means the recommendation in the note:

1. Public profile: `GET /users/{id}` and screen `/users/:id` (nickname, course, about, bio, photo, join date); one's own profile is the same screen with "Editar".
2. Photo shown in the profile, the shell, posts, comments and the feed (not the recommendation: the recommendation was profile and shell only).
3. Photo stored as an attachment of the new type `AVATAR`, one per user, tied to the user; a replacement discards the previous one by `purge_at`.
4. Photo delivered by `GET /users/{id}/avatar` answering 302 to the presigned URL, with a short `Cache-Control`. (Open again: see plan, every API route needs a token.)
5. JPEG, PNG, WebP, at most 2 MB. The front crops square, scales to 512 px, strips EXIF and GPS when re-encoding; the API checks only type and size. No photo: the front shows initials. The photo can be removed.
6. `about`: plain text, up to 160 characters, no line break. `bio`: Markdown, up to 5000 characters, AD-039/042 rules (no HTML, no image, no `@` that notifies). Both optional; empty clears.
7. One edit screen (nickname, course, about, bio, photo) with react-hook-form and the Kubb schema. In `PATCH /me`, empty string clears `about` and `bio`; omitted or `null` leaves it (AD-013). The photo has its own routes: ask for upload, confirm, remove.
8. A banned user cannot edit (already true). No report or moderator removal of a profile in this feature (goes to "Adiado", accepted risk in a new AD). The LGPD export includes bio, about and photo, and account deletion erases the three.

## Round 2 (2026-12-11)

User, verbatim: "A1 B todos os lugares que usam AuthorResponse / C1 ok / C2 visivel sem marca / C3 ok / C4 ok / ok"

- A1: `avatarUrl` presigned inside the author, computed in batch; no `GET /users/{id}/avatar` route (supersedes answer 4 of round 1).
- B: every response that uses `AuthorResponse` carries `avatarUrl` (posts, comments, notifications, search).
- C1: unknown or deleted-account id on `GET /users/{id}` is 404 `user_not_found`.
- C2: a banned user's profile stays visible, with no mark.
- C3: any authenticated user may read a profile.
- C4: a profile shows only what exists, no empty section; one's own profile shows an invitation to fill it.
- D (and 9): the five slices S1-S5 proposed: S1 about, bio and `GET /users/{id}`; S2 photo; S3 `avatarUrl` in `AuthorResponse`; S4 profile screen and shell avatar; S5 edit screen.

## Round 3 (2026-12-11)

User, verbatim, to "how do we store the photo?" (options: own `avatar` module and table, or reuse `attachment` with `AVATAR`; `profile` may not use `content`, AD-050): "attachment vira um módulo independente de content"
- Settled: `attachment` becomes a top-level module independent of `content`; photos are its rows (supersedes the "own module" option).

To "how are the two screens organised?": "`/profile` = edição, `/users/:id` = público (Recomendado)" - `/profile` stays the prototype `Perfil` with photo, about and bio added; `/users/:id` is the new public screen, with "Editar" on one's own id leading to `/profile`.

To "does the author's nickname in posts, comments, feed and notifications link to `/users/:id`?": "Sim, foto e apelido (Recomendado)".
