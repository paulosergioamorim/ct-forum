import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import type { User } from 'oidc-client-ts'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { AuthProvider } from 'react-oidc-context'
import { RouterProvider } from 'react-router/dom'
import { userManager } from './auth/oidc'
import { startSession } from './auth/session'
import './index.css'
import { returnToOf } from './lib/returnTo'
import { themeStore } from './lib/themeStore'
import { router } from './router'

startSession(userManager)

themeStore.apply()

const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })

// biome-ignore lint/suspicious/noConfusingVoidType: the library's callback type is `User | void`
function onSigninCallback(user: User | void) {
  void router.navigate(returnToOf(user?.state), { replace: true })
}

// biome-ignore lint/style/noNonNullAssertion: index.html always has #root
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AuthProvider userManager={userManager} onSigninCallback={onSigninCallback}>
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>
    </AuthProvider>
  </StrictMode>,
)
