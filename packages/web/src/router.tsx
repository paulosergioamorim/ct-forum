import { createBrowserRouter } from 'react-router'
import { RequireLogin } from './auth/RequireLogin'
import { AppShell } from './components/AppShell'
import { Placeholder } from './pages/Placeholder'
import { Profile } from './pages/Profile'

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
          { path: '/moderation', element: <Placeholder title="Moderação" /> },
          { path: '/admin', element: <Placeholder title="Administração" /> },
          { path: '*', element: <Placeholder title="Página não encontrada" /> },
        ],
      },
    ],
  },
])
