# Request: web-folder-structure

User, verbatim:

> https://github.com/WebDevSimplified/react-folder-structure a estrutura de arquivos do frontend está ruim, se baseie na versão advanced desse repositório

Mid-turn, verbatim:

> pnpm add --save-dev fallow instale também o fallow para ter code intelligence no frontend

## Answers

- Barrels: "Sim, index.ts por feature (Recomendado)" - each feature exposes an `index.ts` as its public API; others import only through it.
- Execution: "Seguir com o mapeamento acima (Recomendado)" - the mapping proposed in chat (features/auth, feed, votes, comments, edits, reports, new-post, theme; components/ui; layouts; hooks; lib; thin pages), executed in committed slices.

## Proposed mapping (from chat)

```
features/
  auth/       RequireLogin, RoleGuard, oidc*, session, access, reauthGuard, tokenSource, returnTo
  feed/       PostCard, feedParams, api/feed
  votes/      VoteBox, voteAction, voteCache, api/votes
  comments/   CommentComposer, CommentItem, commentCache/Form/Tree, api/comments, sendComment
  edits/      Editors, OwnerMenu, editCache, editRules, api/edits
  reports/    ReportSheet, reportForm
  new-post/   newPostForm, metadataStrip, uploadQueue, api/uploadAttachment
  theme/      ThemeToggle, theme, themeStore
components/ui/  button, ConfirmDialog, OptionsMenu, Loading, QueryState, ProblemScreen, Markdown, icons
layouts/        AppShell, StandalonePage
hooks/          useNearEnd
lib/            cn, relativeTime, problem, markdownLinks, api/client
pages/          route pages only, thin
```

Reference (advanced/src of the repo): `features/<name>/{components,hooks,services,context,index}`, shared `components/ui`, `components/form`, `hooks`, `lib`, `layouts`, `utils`, `pages`; tests beside the code. The repo states no written rules; the layering is inferred from its code.
