import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import type { User } from 'oidc-client-ts'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { AuthProvider } from 'react-oidc-context'
import { RouterProvider } from 'react-router/dom'
import { configureClient } from './api/client'
import { userManager } from './auth/oidc'
import './index.css'
import { themeStore } from './lib/themeStore'
import { createTokenSource } from './lib/tokenSource'
import { router } from './router'

configureClient({
  accessToken: createTokenSource({
    getUser: () => userManager.getUser(),
    renew: () => userManager.signinSilent(),
    now: Date.now,
  }),
  restartLogin: () => {
    void userManager.removeUser().then(() =>
      userManager.signinRedirect({
        state: { returnTo: window.location.pathname + window.location.search },
      }),
    )
  },
})

themeStore.apply()

const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })

// biome-ignore lint/suspicious/noConfusingVoidType: the library's callback type is `User | void`
function onSigninCallback(user: User | void) {
  const returnTo = (user?.state as { returnTo?: string } | undefined)?.returnTo ?? '/'
  void router.navigate(returnTo, { replace: true })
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
