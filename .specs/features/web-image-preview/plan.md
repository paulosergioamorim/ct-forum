# Web image preview

**Approved**: 2026-12-16 - user: "approved in plan mode (/plan: crie uma box de preview para a imagem, com alt e atributos de acessibilidade); alt: autor escreve o alt; preview: miniatura + ampliar em Modal"
**Settled mid-build:** the upload starts when the file is picked, before the author types a description, so `altText` cannot ride on `POST /attachments`: user: "Endpoint PATCH do anexo (Recomendado)" - `PATCH /api/v1/attachments/{id}` carries it, called at publish (AD-105)
**Review:** sent at 4df341a
**Fix pass:** done - the description in the enlarged dialog now sits under the picture (criterion 11), test asserts the order; the other findings (description not in the caption, no tests for 14 and 15, boundary tested at service only) need no change: no criterion asks for them

## Problem

On a post, every attachment is a text link with its name and size (`captures/post-with-attachment.png`: "20261216_08h31m20s_grim.png (106 KB)"). A reader cannot see an attached image without opening it, and the API stores no description of it, so a screen-reader user gets only a file name.

When this ships, an image attached to a post shows as a thumbnail in a box with its description; a click enlarges it in a dialog, and the author can write the description when attaching.

## Shape

This reuses `Modal`, `boxClass`, `formatSize` and the attachment upload flow of `new-post` instead of adding a viewer library. The rules that change an outcome (which types preview, which text is the alt, the length limit of the description) run in `src/lib` plain modules and in the API's `AttachmentServiceImpl`, both under tests.

1. `NewPostPage` (exists) - per image file in the queue the author may type a description; at publish each described image is sent to `PATCH /attachments/{id}` before `createPost`
2. `AttachmentController` (exists) - validates `altText` (at most 300 after trim; empty becomes null) and hands it on
3. `AttachmentServiceImpl` (exists) - persists `attachment.alt_text` (door 1) only for an image type, null for the rest, and only while the file is on no post
4. `PostController` (exists) - `PostAttachmentResponse` carries `altText`, read by `AttachmentDto`
5. `PostPage` (exists) - for an image it renders `ImagePreview` (new), for the rest the existing link
6. `ImagePreview` (new) - thumbnail button, caption, load failure fallback, enlarges in `Modal` (exists)

```mermaid
sequenceDiagram
    participant W as NewPostPage / PostPage
    participant C as AttachmentController
    participant S as AttachmentServiceImpl
    participant P as PostController
    W->>C: 1. PATCH /attachments/{id} (altText)
    C->>S: 2. describe(id, owner, altText)
    S-->>W: 3. 204 (alt_text stored)
    W->>P: 4. getPost -> attachments[].altText
    W->>W: 5-6. ImagePreview renders img alt, opens Modal
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | "attachment" is no longer only a download link: an image attachment is also shown inline (AD-039 said images would come as attachments; this is that); the Markdown body still renders no image |
| stored data | `attachment.alt_text` nullable; existing rows stay null and render as decorative |
| readers | post page; moderation evidence list and account export carry the field too |

```mermaid
erDiagram
    POST ||--o{ ATTACHMENT : "has"
```

New: nothing - one nullable column on `attachment`. One-way constraints: `alt_text` at most 300 characters (door 1).

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `PATCH /api/v1/attachments/{id}` | `altText` (string or null, max 300) | none | `204`, `400` `validation_failed`, `401` without a token, `403` `user_banned`, `404` `attachment_not_found`, `422` `attachment_not_usable` | the owner of the file; anyone else gets 404 |
| `GET /api/v1/posts/{id}` | none | `attachments[].altText` (string or null) | `200`, `401` without a token, `404` `post_not_found` | any signed-in user, as today; the rest get 401 |
| `GET /api/v1/moderation/posts/{id}/attachments` | none | `altText` on each file | `200`, `401` without a token, `403` without a staff role | moderators and admins; the rest get 403 |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| Persisted description | `ALTER TABLE attachment ADD COLUMN alt_text text, ADD CONSTRAINT attachment_alt_text_check CHECK (char_length(alt_text) <= 300)` in `V38__attachment_alt_text.sql` | using `file_name` as the alt: a name like `20261216_08h31m20s_grim.png` tells a screen-reader user nothing |
| Field a consumer binds to | `altText: string \| null` on `PostAttachmentResponse`, `AttachmentDto`, `AttachmentExportDto`, `PATCH` body `UpdateAttachmentRequest` | `altText` on `POST /attachments`: the upload starts when the file is picked, before the author can type |

- Nothing else in this change is hard to reverse

## Criteria

### S1: the author describes an image and the post shows it (P1)

The thinnest path: `altText` through the API, and a thumbnail with its alt on the post page.

**Acceptance Criteria**

1. WHEN the owner of a file that is on no post sends `PATCH /attachments/{id}` with `altText` "Gráfico de limites" for a PNG THEN the system SHALL store it and `GET /posts/{id}` SHALL return `altText: "Gráfico de limites"` on that attachment
   - `"  texto  "` → stored `"texto"`; `""` or only spaces → null; 300 characters → accepted
2. IF `altText` is longer than 300 characters THEN the system SHALL answer 400 `validation_failed`
   - 301 characters → 400
3. WHEN the file is not an image (a PDF) and `altText` is sent THEN the system SHALL store null
   - once the file is on a post → 422 `attachment_not_usable`; someone else's file → 404 `attachment_not_found`
4. WHEN a post has an attachment of type `image/jpeg`, `image/png` or `image/webp` THEN the post page SHALL show a thumbnail `<img>` whose `alt` is the `altText`, in the box of `.specs/features/web-image-preview/captures/post-with-attachment.png` where the link row is today
5. WHEN the attachment has no `altText` THEN the `<img>` SHALL have `alt=""` and the caption SHALL read the file name, its size and "sem descrição"
6. WHEN the attachment is not an image THEN the post page SHALL show the link with name and size that it shows today, opened in a new tab with `rel` holding `noopener`, and no `img`, `video` or `audio`
7. IF the image fails to load THEN the box SHALL show "Não foi possível carregar a imagem" and keep the link to the file

### S2: the author writes the description when attaching (P1)

**Acceptance Criteria**

8. WHEN the author adds an image file to the new post queue THEN the row SHALL show a field "Descrição da imagem (alt)" and the text typed SHALL be sent as `altText` by `PATCH /attachments/{id}` when the author publishes; a row of a PDF SHALL show no such field
9. IF the description is longer than the API's `maxLength` THEN the field SHALL show the sentence of `sentencesOf` under it, with the number taken from the issue
10. WHEN the author leaves the field empty THEN the post SHALL be created and its image shown as in criterion 5

### S3: enlarge in a dialog, with keyboard and screen-reader support (P1)

**Acceptance Criteria**

11. WHEN a reader activates the thumbnail button (click, Enter or Space) THEN the system SHALL open a `Modal` labelled "Imagem: <alt or file name>" with the full image, the description under it and a "Fechar" button
12. WHEN the reader presses Escape or "Fechar" THEN the dialog SHALL close and the focus SHALL return to the thumbnail button
13. The thumbnail button SHALL have `aria-haspopup="dialog"` and `aria-label` "Ampliar imagem: <alt or file name>", a visible focus ring and a target of 44 px (32 px with `dense:`)
14. WHILE reduced motion is on the dialog SHALL open and close without moving (the `reducedMotion="user"` of `AppShell`)
15. WHEN the screen is 375 px or 1280 px wide THEN the thumbnail SHALL not overflow the box and the enlarged image SHALL fit the viewport

## Out of scope

| Excluded | Why |
| --- | --- |
| Editing the description of an attachment already on a post | the editor keeps attachments by id; a later feature |
| Preview of video or PDF | only images were asked |
| Preview in the feed card | the feed shows a count; not asked |
| Image in the Markdown body | AD-039 stays |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Limit of the description | 300 characters | enough for a sentence; the web takes it from the OpenAPI | n |
| Image without description | decorative `alt=""` plus "sem descrição" in the caption | a file name as alt is worse than none | n |
| Alt for an avatar | none; avatars keep their own flow | out of this request | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- ![post with attachment](captures/post-with-attachment.png) - binding - the post page the box is added to; the layout, the paperclip row and the vote box stay
