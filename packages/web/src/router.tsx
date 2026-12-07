import { createBrowserRouter } from 'react-router'
import { RequireLogin } from './auth/RequireLogin'
import { Me } from './pages/Me'

export const router = createBrowserRouter([
  { element: <RequireLogin />, children: [{ path: '*', element: <Me /> }] },
])
