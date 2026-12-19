import { createLoader } from 'nuqs'
import type { LoaderFunction, LoaderFunctionArgs } from 'react-router'
import { getMeQueryOptions } from '@/api/generated/hooks/useGetMe'
import { getPostQueryOptions } from '@/api/generated/hooks/useGetPost'
import { getUnreadNotificationCountQueryOptions } from '@/api/generated/hooks/useGetUnreadNotificationCount'
import { getUserQueryOptions } from '@/api/generated/hooks/useGetUser'
import { listCategoriesQueryOptions } from '@/api/generated/hooks/useListCategories'
import { listCoursesQueryOptions } from '@/api/generated/hooks/useListCourses'
import { listPendingIdentityDeletionsQueryOptions } from '@/api/generated/hooks/useListPendingIdentityDeletions'
import { canAccess, ROUTE_ROLES, signedIn } from '@/features/auth'
import { commentsQueryOptions } from '@/features/comments'
import { categoryOfSlug, feedChoiceParsers, feedQueryOptions } from '@/features/feed'
import { FIRST_STATUS, reportQueueQueryOptions } from '@/features/moderation'
import { FIRST_TAB, notificationsQueryOptions } from '@/features/notifications'
import { searchParsers, searchQueryOptions, searchStateOf } from '@/features/search'
import { emailPreferencesQueryOptions } from '@/features/settings'
import { preload, preloadList } from '@/lib/preload'

/*
 * What the first screen of each route needs is read before the router swaps pages, so the page opens with its data
 * in the cache. A loader waits only for that; whatever the page shows later is started and not waited for.
 */

const me = () => preload(getMeQueryOptions())
const categories = () => preload(listCategoriesQueryOptions())
const courses = () => preload(listCoursesQueryOptions())

/** The loaders run before `RequireLogin` has a token (a login callback, a visitor), so they stand down until a user is stored. */
function whenSignedIn(load: (args: LoaderFunctionArgs) => unknown): LoaderFunction {
  return async (args) => {
    if (await signedIn()) await load(args)
    return null
  }
}

/** The screens of a guarded area ask the API only for those who may open them; the others get the 403 page. */
function whenAllowed(
  area: keyof typeof ROUTE_ROLES,
  load: (args: LoaderFunctionArgs) => unknown,
): LoaderFunction {
  return whenSignedIn(async (args) => {
    const caller = await me()
    if (caller && canAccess(ROUTE_ROLES[area], caller.roles)) await load(args)
  })
}

const feedChoiceOf = createLoader(feedChoiceParsers)
const searchChoiceOf = createLoader(searchParsers)

export const feedLoader = whenSignedIn(async ({ request }) => {
  void me()
  const { cat, sort } = feedChoiceOf(request.url)
  const category = categoryOfSlug((await categories()) ?? [], cat)
  await preloadList(feedQueryOptions({ categoryId: category?.id, sort }))
})

export const searchLoader = whenSignedIn(async ({ request }) => {
  const { q, cat } = searchChoiceOf(request.url)
  const category = categoryOfSlug((await categories()) ?? [], cat)
  const state = searchStateOf(q)
  if (state.kind === 'ready') await preloadList(searchQueryOptions({ q: state.q, categoryId: category?.id }))
})

export const newPostLoader = whenSignedIn(() => Promise.all([categories(), me()]))

export const notificationsLoader = whenSignedIn(() =>
  Promise.all([
    preloadList(notificationsQueryOptions(FIRST_TAB)),
    preload(getUnreadNotificationCountQueryOptions()),
  ]),
)

export const settingsLoader = whenSignedIn(() => preload(emailPreferencesQueryOptions()))

export const profileLoader = whenSignedIn(() => Promise.all([me(), courses()]))

export const userLoader = whenSignedIn(({ params }) => {
  void me()
  return Promise.all([preload(getUserQueryOptions({ path: { id: params.userId ?? '' } })), courses()])
})

export const postLoader = whenSignedIn(({ params }) => {
  const id = params.postId ?? ''
  void me()
  void categories()
  void preloadList(commentsQueryOptions(id))
  return preload(getPostQueryOptions({ path: { id } }))
})

export const moderationLoader = whenAllowed('/moderation', () =>
  preloadList(reportQueueQueryOptions(FIRST_STATUS)),
)

export const adminHomeLoader = whenAllowed('/admin', () => undefined)
export const adminCategoryLoader = whenAllowed('/admin', () => Promise.all([categories(), courses()]))
export const adminCourseLoader = whenAllowed('/admin', courses)
export const adminExclusionLoader = whenAllowed('/admin', () =>
  preload(listPendingIdentityDeletionsQueryOptions()),
)
