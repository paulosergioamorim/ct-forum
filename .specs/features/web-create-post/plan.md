# Web create post

**Approved**: 2026-12-07 - user: "Ok, pode começar"
**Settled mid-build:** none
**Review:** sent at 2a29116
**Fix pass:** done - the refusal sentence leaves the sticky bar and sits in the page flow above it, as novo-limite.png draws; a removal before the PUT starts no longer sends the bytes; tests added for criteria 1, 7 and 19. Not changed: the bar being 24 px wider than the form at 1280 px (same pattern as the Post composer), uploads in flight when the form unmounts (needs an effect), the row showing the original size, and a whitespace-only form closing without asking.

## Problem

The web client has no way to publish. `/new` is a placeholder that says "Em construção", and the "Criar post" button of the navigation leads to it. A student who logs in can read, vote, comment and report (plan `web-feed-post`) but cannot start a conversation, so the roadmap's goal for Fase 4 ("um estudante se cadastra, loga, posta, comenta e vota pela SPA") is missing its first verb. The API already takes the post (`createPost`) and the attachments (`requestAttachmentUpload`, `confirmAttachmentUpload`), but it does not clean image metadata: the roadmap puts that on the front ("o front remove os metadados (EXIF, localização GPS) de imagens antes do upload e avisa que vídeos e PDFs são publicados como enviados"), so a photo taken on a phone would publish where its author lives. The request gives no incident or measurement; the evidence is the placeholder, `openapi.json` and the roadmap sentence above.

When this ships, a student opens "Criar post", picks a category, writes a title and optionally a text and up to 5 files, sees each file upload, publishes, and opens their post; the location and camera data of the images they attach never leave their browser.

## Shape

Reuses the generated client (`useCreatePost`, `useRequestAttachmentUpload`, `useConfirmAttachmentUpload`, `useListCategories`, `useGetMe` by `operationId`), `ConfirmDialog`, `QueryState`, `ThemeToggle`, the problem mapping of `src/lib/problem.ts` and the `ownChrome` route handle of the Post screen (plan `web-feed-post`). The rules that change an outcome run in plain modules under `src/lib` that Vitest reaches without a browser: `newPostForm` (validation, counters, which categories a viewer may use, the limits of files, the sentence of each refusal), `metadataStrip` (the bytes of an image without its metadata) and `uploadQueue` (the state of each file); the components only call them.

1. browser opens `/new` -> `NewPostPage` (new) - `listCategories` for the chips, `getMe` for `courseId` and `roles`; `newPostForm.canUse` disables a closed category
2. "Adicionar arquivo" -> `metadataStrip` (new, `src/lib`) - for JPEG, PNG and WebP returns the same image without its metadata; GIF, PDF and video pass as they are; an image it cannot read stops here
3. the file -> `AttachmentController` (exists) through `requestAttachmentUpload` - answers the presigned `PUT` url and headers
4. the file -> object storage (exists) - an `XMLHttpRequest` `PUT` with those headers, because `fetch` cannot report upload progress (the only XHR of the client, in `src/api`)
5. `confirmAttachmentUpload` (exists) - marks the file `READY`; the row shows "enviado"
6. "Publicar" -> `PostController` (exists) through `createPost` with `attachmentIds` of the rows "enviado", in list order
7. out: `201` shows the "Publicado" card with "Ver o post" (`/posts/:id`) and "Escrever outro"; the cached `listPosts` pages are invalidated so the feed shows the post; a refusal shows its sentence and keeps the form

```mermaid
sequenceDiagram
    participant P as NewPostPage
    participant M as metadataStrip
    participant A as AttachmentController
    participant S as object storage
    participant C as PostController
    P->>M: 2. image file
    M-->>P: bytes without metadata, or a refusal
    P->>A: 3. requestAttachmentUpload(name, type, size)
    A-->>P: uploadUrl, uploadHeaders
    P->>S: 4. PUT bytes with progress
    P->>A: 5. confirmAttachmentUpload
    P->>C: 6. createPost(categoryId, title, body, attachmentIds)
    C-->>P: 7. 201 post, or the refusal code
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nothing renamed; "attachment" in the web client now also has the state of an upload (`enviando`, `enviado`, `erro`) that lives only in the page |
| stored data | nothing to migrate: the API stores what it always did |
| readers | the feed and the Post screen show the new post; the Post screen already lists attachments (plan `web-feed-post`) |

```mermaid
erDiagram
    Category ||--o{ Post : holds
    Post ||--o{ Attachment : carries
    UserProfile ||--o{ Attachment : owns
```

New: nothing - the client writes through routes that exist. One-way constraints: none.

## Surface

None - nothing consumed outside; the screen calls routes that exist and changes none of them.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| None | the metadata module is a plain function `stripMetadata(bytes, contentType)` in `src/lib`, replaceable by another body without touching a caller | a third-party EXIF library (a new dependency over the bytes of the user) and a canvas re-encode (loses quality, size and GIF frames) - AD-073 |

- Nothing else in this change is hard to reverse

## Criteria

### S1: publish a post with a title and a text (P1)

A student opens `/new`, chooses a category, writes, publishes and opens the post.

**Acceptance Criteria**

1. WHEN a student opens "Criar post" THEN the system SHALL show the screen in `.specs/features/web-create-post/captures/novo-light.png` and `novo-dark.png` (`novo.dc.html`): "Novo post" in the header with the close button and the theme button, the chips of `listCategories` with none chosen, the fields "2. Título" and "3. Texto (opcional)" with the placeholders "Resuma em uma frase" and "Escreva em Markdown…", the Markdown note, "Cancelar" and "Publicar"; the page title is "Criar post · Fórum"
   - WHILE the categories load it SHALL show "Carregando…"; IF they fail it SHALL show the error and "Tentar novamente" (`QueryState`)
2. WHEN a student uses a chip THEN the system SHALL mark only that chip pressed (`aria-pressed`) and unmark the one before
3. WHILE the title or the text changes the system SHALL show their lengths as `n/150` and `n/10000`
4. WHEN a student uses "Publicar" with a category chosen and a title of 3 to 150 characters after trim THEN the system SHALL send `createPost` with the `categoryId`, the trimmed title and the text, and no `body` when the text is blank
   - "  ab  " → nothing sent; "abc" → sent; 150 characters → sent; 151 → nothing sent
5. IF "Publicar" is used with no category, or a title of fewer than 3 or more than 150 characters after trim THEN the system SHALL send nothing and show "Escolha uma categoria." and/or "O título precisa de 3 a 150 caracteres." as `novo-erros.png` draws
6. IF the text has more than 10000 characters THEN the system SHALL send nothing and show "O texto pode ter no máximo 10000 caracteres."
   - 10000 → sent; 10001 → nothing sent
7. WHEN `createPost` answers 201 THEN the system SHALL replace the form with the card in `novo-publicado.png`: "Publicado", the title, "em <categoria> · <n> anexo(s)" with the number of attached files, "Ver o post" and "Escrever outro", and SHALL invalidate the cached lists of posts
8. WHEN the student uses "Ver o post" THEN the system SHALL open `/posts/<id>` of the new post; WHEN they use "Escrever outro" THEN it SHALL show the empty form
9. IF `createPost` answers 429 THEN the system SHALL show "Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos." as `novo-limite.png` draws, and keep what was typed
10. IF `createPost` answers another refusal THEN the system SHALL show one sentence above "Publicar" and keep what was typed: 400 the first `errors[].detail`, or the `detail` when there is none; 403 `user_banned` "Você não pode publicar agora."; 403 `course_not_allowed` "Esta categoria não aceita posts do seu curso."; 404 `category_not_found` "Esta categoria não existe mais."
11. WHILE `createPost` is in flight the system SHALL keep "Publicar" disabled, so one use sends one post
12. WHERE a category has `allowedCourseIds` that are not empty, WHEN the viewer is a STUDENT whose `courseId` is not in the list (or is null) THEN the system SHALL show its chip disabled; a MODERATOR or an ADMIN, a student whose course is in the list and any category with an empty list SHALL have it enabled (AD-073)
13. WHEN a student uses the close button or "Cancelar" with the form empty THEN the system SHALL open the feed; WHEN the form holds a title, a text or a file THEN it SHALL open a dialog "Descartar este post?" with "Voltar" and "Descartar"; "Descartar" opens the feed, "Voltar" and Escape close the dialog and keep the form (AD-073)
14. The system SHALL work at 390 px (the captures' size) and at 1280 px, with the content at most 72ch, every control at least 44 px and every colour from the theme tokens; on a phone the header and the "Cancelar"/"Publicar" bar take the place of the shell's header and tab bar, and from 1280 px the shell stays (AD-068, AD-069)

### S2: attach files and watch them upload (P1)

A student attaches up to 5 files, sees each one upload, removes one, and publishes the post with them.

**Acceptance Criteria**

15. WHEN a student uses "Adicionar arquivo" THEN the system SHALL open the file picker for several files of `image/jpeg`, `image/png`, `image/webp`, `image/gif`, `application/pdf`, `video/mp4` and `video/webm`, and SHALL list each chosen file with its name, its size as "1,2 MB" and the badge "enviando 0%"
16. WHEN a file is listed THEN the system SHALL send `requestAttachmentUpload` with its `fileName`, `contentType` and `size`, `PUT` the bytes to `uploadUrl` with `uploadHeaders`, show the bar and "enviando <n>%" as `novo-anexos.png` draws, and on the end send `confirmAttachmentUpload` and show the badge "enviado"
17. IF a step of an upload fails THEN the system SHALL show the badge "erro" and, under the row, the sentence below with the `code` in parentheses, and keep the other rows going: 422 `attachment_type_not_allowed` "Tipo de arquivo não permitido (attachment_type_not_allowed)."; 422 `attachment_too_large` "Arquivo grande demais para o seu tipo (attachment_too_large)."; 422 `attachment_quota_exceeded` "Você atingiu o limite de armazenamento (attachment_quota_exceeded)."; 422 `attachment_content_mismatch` "O arquivo não é do tipo informado (attachment_content_mismatch)."; 409 `attachment_not_uploaded` "O envio não terminou (attachment_not_uploaded)."; 429 "Muitos envios em pouco tempo. Tente de novo em instantes."; a refused or failed `PUT` or a lost connection "Falha no envio. Remova e tente de novo."
18. WHEN a student uses "Remover <nome>" THEN the system SHALL take the row out of the list, abort its upload when it is running, and update "n/5"
19. WHILE the list holds 5 files the system SHALL show "Limite de 5 anexos atingido" on the add button, disabled, and WHEN a pick holds more files than free places THEN it SHALL list only the ones that fit, in the order picked; the count includes rows with "erro"
20. IF a pick holds a video while the list already holds one (or two videos in the same pick) THEN the system SHALL not list the extra ones and SHALL show "Só 1 vídeo por post." under the list
21. WHILE any row is "enviando" the system SHALL keep "Publicar" disabled; WHEN the student publishes THEN `createPost` SHALL carry `attachmentIds` of the rows "enviado" in list order and leave the rows with "erro" out, and the card of criterion 7 SHALL count only the sent ones
22. IF `createPost` answers 422 `attachment_not_usable` or `attachment_limit_exceeded` THEN the system SHALL show "Algum anexo não pode ser usado. Remova-o e tente de novo." and keep the form
23. The system SHALL show under the list the notice "Removemos a localização das imagens. Vídeos e PDFs são publicados como enviados: remova dados de localização antes." (AD-073)

### S3: remove the metadata of images before they leave the browser (P1)

What the student attaches as an image reaches the storage without location, camera or author data.

**Acceptance Criteria**

24. WHEN a JPEG is added THEN the system SHALL send, and declare as `size`, the same image without its EXIF, XMP, IPTC and comment segments, keeping the pixel data and the orientation
    - JPEG with GPS and orientation 6 → no GPS bytes, orientation 6, same scan bytes; JPEG with no metadata → the same bytes; a JPEG with orientation 1 and GPS → no EXIF segment at all
25. WHEN a PNG is added THEN the system SHALL send it without `eXIf`, `tEXt`, `zTXt`, `iTXt` and `tIME`, every other chunk as it was
26. WHEN a WebP is added THEN the system SHALL send it without its `EXIF` and `XMP ` chunks, with the matching flags of `VP8X` cleared and the RIFF size corrected
    - a WebP with only `VP8 ` → the same bytes; a WebP with `VP8X` and `EXIF` → `EXIF` gone, flag bit 3 cleared, RIFF size equal to the file length minus 8
27. WHEN a GIF, a PDF or a video is added THEN the system SHALL send it as it is
28. IF an image of those three types is cut short or its structure cannot be read THEN the system SHALL send nothing about it, show "erro" and "Não foi possível ler a imagem para remover a localização."
    - a JPEG with no end marker → error; a PNG with a chunk length past the end of the file → error; a text file whose name ends in jpg → error

## Out of scope

| Excluded | Why |
| --- | --- |
| Attaching or changing files when editing an existing post | the API takes `attachmentIds` on edit (plan `attachments`), but the edit screen of `web-feed-post` edits text only; its own plan |
| A preview, a thumbnail or the inline display of the chosen files | AD-039 forbids showing an attachment inline |
| Drag and drop of files, paste of an image, retry of a failed upload | the prototype draws none; "Remover" and "Adicionar arquivo" again do the same |
| A draft saved between visits | the prototype draws none |
| A Markdown preview of the text | the prototype draws none |
| Metadata of PDFs and videos, and of GIFs | the notice tells the student; the user chose no change for GIF (AD-073) |
| Deleting an unlinked attachment when the student removes it | the API has no such route; its cleanup deletes what stays unlinked for 24 hours (plan `attachments`) |
| Sample data for the prototype's posts | user: "Não, uso o que a API já tem" (plan `web-feed-post`) |
| The "Rascunho" or "Salvar" actions | the prototype draws none |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Where the screen lives | `/new`, the route the navigation already has, replacing the placeholder | the shell's "Criar post" button already points there | n |
| Sentences the prototype does not draw (criteria 6, 10, 17, 19-20, 22) | written in the voice of the prototype, in Portuguese, with the code in parentheses where the prototype does so for files | a refusal needs a sentence; the wording is reversible | n |
| A failed row can stay in the list | it counts toward the 5 and does not block publishing; the student removes it | the prototype's counter `fileCount` counts every row | n |
| `contentType` of a file the browser cannot name | `application/octet-stream`, which the API refuses with `attachment_type_not_allowed` | the API holds the list of types | n |
| The size shown | `1,2 MB` style with a decimal comma and one decimal from 1 MB, `KB` below | matches the prototype's "1,2 MB" and "48 MB" | n |
| Chips order | the order `listCategories` answers | the prototype's five names are sample data | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| "Cancelar" and the close button leave without asking | a dialog "Descartar este post?" when the form holds something | y - AD-073 |
| every chip enabled | a chip of a category closed to the viewer's course disabled | y - AD-073 |
| the chips Cálculo, Computação, Cantina, Avisos, Carreira | the categories of `listCategories` | y - AD-073 |
| "Imagens, vídeos e PDFs são publicados como enviados: remova dados de localização antes." | "Removemos a localização das imagens. Vídeos e PDFs são publicados como enviados: remova dados de localização antes." | y - AD-073 |

## Sources

- Design prototype "Fórum universitário — protótipo de design", artboard `Novo` (https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796559159-adc6`, read 2026-12-07) - binding - the screen, its states and its sentences; AD-068
- ![novo-light](captures/novo-light.png) - binding - the empty form
- ![novo-dark](captures/novo-dark.png) - binding - the empty form in the dark theme
- ![novo-erros](captures/novo-erros.png) - binding - the validation sentences
- ![novo-anexos](captures/novo-anexos.png) - binding - the file rows (the text of the field is not drawn by the renderer)
- ![novo-limite](captures/novo-limite.png) - binding - the refusal for 3 posts
- ![novo-publicado](captures/novo-publicado.png) - binding - the card after publishing
- `novo.dc.html` - binding - the structure of the artboard
- `ROADMAP.md`, Fase 4 - binding - "o front remove os metadados ... e avisa que vídeos e PDFs são publicados como enviados"
- `packages/api/openapi.json` - binding - `createPost`, `requestAttachmentUpload`, `confirmAttachmentUpload` and their codes
