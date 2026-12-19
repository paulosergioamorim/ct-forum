import { QueryClientProvider } from '@tanstack/react-query'
import { ReactQueryDevtools } from '@tanstack/react-query-devtools'
import type { User } from 'oidc-client-ts'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { AuthProvider } from 'react-oidc-context'
import { RouterProvider } from 'react-router/dom'
import { startSession, userManager } from '@/features/auth'
import './index.css'
import { returnToOf } from '@/features/auth'
import { themeStore } from '@/features/theme'
import { queryClient } from '@/lib/queryClient'
import { router } from './router'

startSession(userManager)

themeStore.apply()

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
        <ReactQueryDevtools initialIsOpen={false} buttonPosition="bottom-right" />
      </QueryClientProvider>
    </AuthProvider>
  </StrictMode>,
)
