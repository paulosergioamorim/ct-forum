import type { ReactNode } from 'react'
import { createBrowserRouter, type RouteObject } from 'react-router'
import { RequireLogin } from './auth/RequireLogin'
import { RoleGuard } from './auth/RoleGuard'
import { AppShell } from './components/AppShell'
import { ROUTE_ROLES } from './lib/access'
import { NotFound } from './pages/NotFound'
import { Placeholder } from './pages/Placeholder'
import { Profile } from './pages/Profile'

function guarded(path: keyof typeof ROUTE_ROLES, page: ReactNode): RouteObject {
  return {
    element: <RoleGuard required={ROUTE_ROLES[path]} />,
    children: [{ element: <AppShell />, children: [{ path, element: page }] }],
  }
}

export const router = createBrowserRouter([
  {
    element: <RequireLogin />,
    children: [
      {
        element: <AppShell />,
        children: [
          { path: '/', element: <Placeholder title="Início" /> },
          { path: '/search', element: <Placeholder title="Buscar" /> },
          { path: '/new', element: <Placeholder title="Criar post" /> },
          { path: '/notifications', element: <Placeholder title="Notificações" /> },
          { path: '/profile', element: <Profile /> },
          { path: '/posts/:postId', element: <Placeholder title="Post" /> },
        ],
      },
      guarded('/moderation', <Placeholder title="Moderação" />),
      guarded('/admin', <Placeholder title="Administração" />),
      { path: '*', element: <NotFound /> },
    ],
  },
])
