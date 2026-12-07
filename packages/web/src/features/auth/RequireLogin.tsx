import { useEffect } from 'react'
import { useAuth } from 'react-oidc-context'
import { Outlet, useLocation } from 'react-router'

export function RequireLogin() {
  const auth = useAuth()
  const location = useLocation()
  const { isLoading, isAuthenticated, activeNavigator, error, signinRedirect } = auth
  const mustLogin = !isLoading && !isAuthenticated && !activeNavigator && !error

  // useEffect approved by the user (web-foundation, S1, "2"): the redirect to Keycloak is a side effect that
  // can only run once the library has finished the code exchange; without it the page stays blank.
  useEffect(() => {
    if (mustLogin) {
      void signinRedirect({ state: { returnTo: `${location.pathname}${location.search}${location.hash}` } })
    }
  }, [mustLogin, signinRedirect, location])

  if (error) {
    return (
      <main>
        <h1>Não foi possível entrar</h1>
        <p>{error.message}</p>
        <button type="button" onClick={() => void signinRedirect()}>
          Tentar novamente
        </button>
      </main>
    )
  }
  if (!isAuthenticated) return <main>Entrando…</main>
  return <Outlet />
}
