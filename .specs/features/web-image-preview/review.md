# Review: web-image-preview

Reviewer: fresh sub-agent. Range: commits after b87215c (a08b7a0, ec9b015, 231ae70, 4df341a, aee72f7); the tree was clean.
Browser: Playwright MCP, 1280 px and 375 px, stack up (web, API, Keycloak), user `student`. Unit tests were not run; only read.

## Verdict

Not fully delivered. 14 of 15 criteria pass in the running app (the API ones, 2 and 3, were checked by reading their tests only, see below). Criterion 11 FAILS on one clause: the description is above the image in the dialog, not under it. Two lesser findings follow. Nothing was changed in the code.

Test data created (all as `student`): post "[review] imagens" (id 01a27fdd-f3ad-75de-8c11-a70db66d8620, category Cálculo) with review-red.png (alt "Quadrado vermelho de teste"), review-blue.png (no alt) and review-doc.pdf. A second, unpublished form left two uploaded files (review-red.png, review-doc.pdf) as orphan uploads; the form was abandoned, no post. A first publish attempt with a 356-character alt was refused by the form, so nothing was sent. Test files were copied to packages/web/.playwright-mcp (git-ignored; `git status` clean).

## Criteria

| # | Result | Evidence |
| - | ------ | -------- |
| 1 | PASS | Red PNG published with alt "Quadrado vermelho de teste" through the form (PATCH before createPost); the post page then shows `<img alt="Quadrado vermelho de teste">`, so `altText` came back from `GET /posts/{id}`. Trim/blank/300: only by tests (below). |
| 2 | PASS (tests only) | The 301-character case is 400 in `AttachmentControllerTest` (would fail if the bound were wrong). The form refused 356 characters before sending. |
| 3 | PASS (tests only) | PDF stores null (`AttachmentAltTextServiceTest`); 404 for another owner and 422 once on a post are in `AttachmentControllerTest`. Not exercised by curl. |
| 4 | PASS | `<img alt=altText>` in a `figure` box where the link row was (screenshot at 1280, same box style as the capture). |
| 5 | PASS | Blue PNG: `img alt=""`, caption "review-blue.png (912 B) sem descrição". |
| 6 | PASS | PDF row is the old link, `target=_blank rel="noopener noreferrer"`, name and size; no `img/video/audio` for it. |
| 7 | PASS (forced) | I swapped the `src` of the thumbnail to a bad URL in the page (not a network stub): box showed "Não foi possível carregar a imagem", no button, the link to the file stayed. |
| 8 | PASS | Image rows show label "Descrição da imagem (alt)"; PDF row shows none. Typed text arrived as the alt on the post page. |
| 9 | PASS | 356 characters: "A descrição pode ter no máximo 300 caracteres." in an `alert` under the field, nothing published. |
| 10 | PASS | Blue image left empty: post created, shown as in criterion 5. |
| 11 | FAIL (partial) | Click, Enter and Space all open `dialog "Imagem: Quadrado vermelho de teste"` with the full image and a "Fechar" button; without alt it is "Imagem: review-blue.png". But the description is placed above the image, not under it (screenshots at 1280 and 375). Without alt the text is "Imagem sem descrição" and the image is decorative. |
| 12 | PASS | Escape and "Fechar" both closed the dialog; `document.activeElement` was the thumbnail button afterwards. |
| 13 | PASS | `aria-haspopup="dialog"`, `aria-label="Ampliar imagem: <alt or name>"`, focus ring (2px solid blue, `:focus-visible`) on Tab, button height 192 px (min-h-11 / dense:min-h-8 in code). |
| 14 | PASS | With `prefers-reduced-motion: reduce` emulated, the opening sampled `transform: none` after the first frame; only a short opacity fade remains. |
| 15 | PASS | 375 px: figure 33-342, image inside the box, document `scrollWidth` 375, dialog 16-359 wide and 258-541 high in an 800 px viewport, image inside the dialog. 1280 px: dialog 757 px high in 900 px. |

## Problems

1. Criterion 11, "the description under it": `ImagePreview.tsx` puts the `<p>` with the description before the image (same row as "Fechar"). Fix: move it below the `img`, or change the criterion. Its test (`criterion 11`) only checks that the dialog text contains the description, so it would pass either order and does not guard the rule.
2. The description is never visible on the page itself, only in the dialog and to screen readers; the caption of a described image shows file name and size only. The plan's problem statement says "a thumbnail in a box with its description" but no criterion demands it. A product call, not a failure.
3. Test gaps (rules that would not fail if wrong): criterion 14 (reduced motion) and criterion 15 (fits 375/1280) have no test; the criterion 13 target size and focus ring are not asserted; the `ImagePreview` criterion 7 test passes whether or not the focus handling is right. Criterion 6 in `previewable.test.ts` and `PostPage.test.tsx` is solid (a wrong type list or an `img` for a PDF would fail). The trim/blank rules are covered by `UpdateAttachmentRequestTest`; the 300-character boundary at the controller is covered only for 301, and 300 only through the service.
4. Minor: when the thumbnail fails to load the button disappears, so the dialog focus return has nothing to land on (no effect unless it fails while open).

Note: the dialog is a native `<dialog>` (no `role` attribute; the accessibility tree names it correctly).
