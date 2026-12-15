import { useEffect, useSyncExternalStore } from 'react'
import { useAuth } from 'react-oidc-context'
import { Outlet, useLocation } from 'react-router'
import { Button } from '@/components/ui/button'
import { AccountDeleted } from './AccountDeleted'
import { accountStatus } from './accountStatus'

export function RequireLogin() {
  const auth = useAuth()
  const location = useLocation()
  const deleted = useSyncExternalStore(accountStatus.subscribe, accountStatus.isDeleted)
  const { isLoading, isAuthenticated, activeNavigator, error, signinRedirect } = auth
  const mustLogin = !isLoading && !isAuthenticated && !activeNavigator && !error

  // useEffect approved by the user (web-foundation, S1, "2"): the redirect to Keycloak is a side effect that
  // can only run once the library has finished the code exchange; without it the page stays blank.
  useEffect(() => {
    if (mustLogin) {
      void signinRedirect({ state: { returnTo: `${location.pathname}${location.search}${location.hash}` } })
    }
  }, [mustLogin, signinRedirect, location])

  if (deleted) return <AccountDeleted />
  if (error) {
    return (
      <main className="mx-auto flex max-w-[36rem] flex-col items-start gap-4 p-4 md:py-12">
        <h1 className="text-2xl font-semibold">Não foi possível entrar</h1>
        <p className="text-[15px]">{error.message}</p>
        <Button onClick={() => void signinRedirect()}>Tentar novamente</Button>
      </main>
    )
  }
  if (!isAuthenticated) return <main className="p-4 text-sm text-muted-foreground">Entrando…</main>
  return <Outlet />
}
