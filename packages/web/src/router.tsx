import { NuqsAdapter } from 'nuqs/adapters/react-router/v8'
import { createBrowserRouter, type RouteObject } from 'react-router'
import { Loading } from '@/components/ui/Loading'
import { RequireLogin, ROUTE_ROLES, RoleGuard } from '@/features/auth'
import { AppShell } from '@/layouts/AppShell'
import { RouteError } from '@/layouts/RouteError'
import {
  adminCategoryLoader,
  adminCourseLoader,
  adminExclusionLoader,
  adminHomeLoader,
  feedLoader,
  moderationLoader,
  newPostLoader,
  notificationsLoader,
  postLoader,
  profileLoader,
  searchLoader,
  settingsLoader,
  userLoader,
} from './loaders'
import { AdminCategoryPage } from './pages/AdminCategoryPage'
import { AdminCoursePage } from './pages/AdminCoursePage'
import { AdminExclusionPage } from './pages/AdminExclusionPage'
import { AdminPage } from './pages/AdminPage'
import { Feed } from './pages/Feed'
import { ModerationPage } from './pages/ModerationPage'
import { NewPostPage } from './pages/NewPostPage'
import { NotFound } from './pages/NotFound'
import { NotificationsPage } from './pages/NotificationsPage'
import { PostPage } from './pages/PostPage'
import { Profile } from './pages/Profile'
import { SearchPage } from './pages/SearchPage'
import { SettingsPage } from './pages/SettingsPage'
import { UserPage } from './pages/UserPage'

// Each route's `loader` reads what its first screen needs before the router swaps pages (see loaders.ts).
/** The pages of a guarded area: the roles are asked once, before the shell. */
function guarded(area: keyof typeof ROUTE_ROLES, pages: RouteObject[]): RouteObject {
  return {
    element: <RoleGuard required={ROUTE_ROLES[area]} />,
    children: [{ element: <AppShell />, children: pages }],
  }
}

const HydrateLoading = () => <Loading className="p-4" />

export const routes: RouteObject[] = [
  {
    element: (
      <NuqsAdapter>
        <RequireLogin />
      </NuqsAdapter>
    ),
    HydrateFallback: HydrateLoading,
    ErrorBoundary: RouteError,
    children: [
      {
        element: <AppShell />,
        children: [
          { path: '/', Component: Feed, loader: feedLoader },
          { path: '/search', handle: { ownHeader: true }, Component: SearchPage, loader: searchLoader },
          { path: '/new', handle: { ownChrome: true }, Component: NewPostPage, loader: newPostLoader },
          {
            path: '/notifications',
            handle: { ownHeader: true },
            Component: NotificationsPage,
            loader: notificationsLoader,
          },
          { path: '/profile', handle: { ownHeader: true }, Component: Profile, loader: profileLoader },
          { path: '/settings', Component: SettingsPage, loader: settingsLoader },
          { path: '/users/:userId', Component: UserPage, loader: userLoader },
          { path: '/posts/:postId', handle: { ownChrome: true }, Component: PostPage, loader: postLoader },
        ],
      },
      guarded('/moderation', [
        {
          path: '/moderation',
          handle: { ownChrome: true },
          Component: ModerationPage,
          loader: moderationLoader,
        },
      ]),
      guarded('/admin', [
        { path: '/admin', handle: { ownHeader: true }, Component: AdminPage, loader: adminHomeLoader },
        {
          path: '/admin/category',
          handle: { ownHeader: true },
          Component: AdminCategoryPage,
          loader: adminCategoryLoader,
        },
        {
          path: '/admin/course',
          handle: { ownHeader: true },
          Component: AdminCoursePage,
          loader: adminCourseLoader,
        },
        {
          path: '/admin/exclusion',
          handle: { ownHeader: true },
          Component: AdminExclusionPage,
          loader: adminExclusionLoader,
        },
      ]),
      { path: '*', Component: NotFound },
    ],
  },
]

export const router = createBrowserRouter(routes)
