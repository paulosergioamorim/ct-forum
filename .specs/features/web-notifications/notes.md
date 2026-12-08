# Notes (web-notifications, before the plan)

## Settled in the grilling

- Q1 Scope: only the `/notifications` screen (list, mark one read, mark all read) and the refresh of the bell counter already in `AppShell`. Out: preferences, filters by type, real-time push.
- Q2 A click marks the notification read in the handler (no effect) and goes to `/posts/:postId`. No anchor or highlight on the comment (`sourceId`); that deep link is a future item.
- Q3 (corrected) The list is a `useInfiniteQuery` over `listNotifications` (cursor `nextCursor`, `limit` 20) with infinite scroll through `useNearEnd`, like the moderation queue. "Carregar mais" shows only when fetching the next page failed.
- Q4 After marking one or all, invalidate `unread-count` and the list. No polling; new items arrive on window focus or when the screen opens.
- Q5 Marking read is optimistic (as `voteCache`), with rollback and `notify.error` on refusal (403 banned, 404).
- Q6 Edge cases: `actor` null reads "Alguém"; `preview` null shows no excerpt; `DELETED_BY_AUTHOR` / `REMOVED_BY_MODERATOR` show "Conteúdo removido" in place of the preview; the item stays clickable. Text in pt-BR: "respondeu ao seu post" / "mencionou você".
- Q7 States: empty list "Nenhuma notificação"; load error in place (`QueryState`); "Marcar todas como lidas" disabled when the counter is 0. Unit tests for the text rules and a Playwright e2e.

## Open

- Does the design prototype (AD-068) have a notifications artboard? To check before the plan; if not, ask the user for the look.
- `maxPages` on the infinite query: not in the first version unless needed (see below).

## `useInfiniteQuery` with infinite scroll: pros and cons (the user asked to keep this)

Performance claims are reasoning, not measurements.

Pros
- Continuous reading: the user only scrolls; natural for a list read top to bottom.
- Per-page cache: `pages[]` is kept, so coming back to the screen shows what was loaded.
- Same pattern as the feed, comments and moderation (`useNearEnd`, same test shape).
- Light first load (20 items); cursor paging has no `OFFSET` and no duplicates when a new notification arrives.

Cons
- DOM and memory grow without a limit when the user scrolls far (no virtualization). Low risk here: short items, few users go deep.
- Refetch on window focus refetches all loaded pages, one request each, in sequence (5 pages = 5 requests).
- Optimistic update is more work: the item sits at `pages[n].items[i]` (there is `voteCache` / `commentCache` as a model).
- Accessibility: the page footer is unreachable by keyboard (more content always appears); screen readers need a notice for new items.
- Scroll position may not be restored after going to the post and back (check with `data-scroll-root` and the router).
- Tests: jsdom has no `IntersectionObserver`; use a `FakeObserver` as `ModerationPage.test.tsx` does.

Alternative: a "Carregar mais" button. The user controls the pace, the footer stays reachable and there is no observer to test, but it costs a click per page and differs from the rest of the app.

Recommendation: keep infinite scroll. If the refetch on focus weighs, limit it with `maxPages` or turn off `refetchOnWindowFocus` for this query only; decide it in the plan.
