import { NuqsAdapter } from 'nuqs/adapters/react-router/v8'
import { createBrowserRouter, type RouteObject } from 'react-router'
import { Loading } from '@/components/ui/Loading'
import { RequireLogin, ROUTE_ROLES, RoleGuard } from '@/features/auth'
import { AppShell } from '@/layouts/AppShell'

// Pages are loaded on demand: each route's chunk is fetched the first time it is opened.
const placeholder = (title: string) => async () => {
  const { Placeholder } = await import('@/pages/Placeholder')
  return { element: <Placeholder title={title} /> }
}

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
    children: [
      {
        element: <AppShell />,
        children: [
          { path: '/', lazy: async () => ({ Component: (await import('@/pages/Feed')).Feed }) },
          {
            path: '/search',
            handle: { ownHeader: true },
            lazy: async () => ({ Component: (await import('@/pages/SearchPage')).SearchPage }),
          },
          {
            path: '/new',
            handle: { ownChrome: true },
            lazy: async () => ({ Component: (await import('@/pages/NewPostPage')).NewPostPage }),
          },
          {
            path: '/notifications',
            handle: { ownHeader: true },
            lazy: async () => ({ Component: (await import('@/pages/NotificationsPage')).NotificationsPage }),
          },
          {
            path: '/profile',
            handle: { ownHeader: true },
            lazy: async () => ({ Component: (await import('@/pages/Profile')).Profile }),
          },
          {
            path: '/users/:userId',
            lazy: async () => ({ Component: (await import('@/pages/UserPage')).UserPage }),
          },
          {
            path: '/posts/:postId',
            handle: { ownChrome: true },
            lazy: async () => ({ Component: (await import('@/pages/PostPage')).PostPage }),
          },
        ],
      },
      guarded('/moderation', [
        {
          path: '/moderation',
          handle: { ownChrome: true },
          lazy: async () => ({ Component: (await import('@/pages/ModerationPage')).ModerationPage }),
        },
      ]),
      guarded('/admin', [
        {
          path: '/admin',
          handle: { ownHeader: true },
          lazy: async () => ({ Component: (await import('@/pages/AdminPage')).AdminPage }),
        },
        {
          path: '/admin/category',
          handle: { ownHeader: true },
          lazy: async () => ({ Component: (await import('@/pages/AdminCategoryPage')).AdminCategoryPage }),
        },
        {
          path: '/admin/course',
          handle: { ownHeader: true },
          lazy: async () => ({ Component: (await import('@/pages/AdminCoursePage')).AdminCoursePage }),
        },
        {
          path: '/admin/exclusion',
          handle: { ownHeader: true },
          lazy: placeholder('Exclusões'),
        },
      ]),
      { path: '*', lazy: async () => ({ Component: (await import('@/pages/NotFound')).NotFound }) },
    ],
  },
]

export const router = createBrowserRouter(routes)
