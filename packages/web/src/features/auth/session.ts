import type { UserManager } from 'oidc-client-ts'
import { configureClient } from '@/api/client'
import { accountStatus } from './accountStatus'
import { createTokenSource } from './tokenSource'

type Manager = Pick<UserManager, 'getUser' | 'signinSilent' | 'removeUser' | 'signinRedirect'> & {
  events: Pick<UserManager['events'], 'addSilentRenewError'>
}

/**
 * Connects the API client to the OIDC session: the token for each call, and a single way out when
 * the session cannot be kept: a 401, or a renewal the identity provider refuses, both clear the
 * stored user and send the visitor to the login once (criterion 3).
 */
export function startSession(
  manager: Manager,
  where: () => string = () => window.location.pathname + window.location.search,
  storage?: Storage,
) {
  const restartLogin = () => {
    void manager.removeUser().then(() => manager.signinRedirect({ state: { returnTo: where() } }))
  }
  let sessionLost = () => {}
  const accessToken = createTokenSource({
    getUser: () => manager.getUser(),
    renew: () =>
      manager.signinSilent().catch((error: unknown) => {
        sessionLost()
        throw error
      }),
    now: Date.now,
  })
  ;({ sessionLost } = configureClient(
    { accessToken, restartLogin, accountDeleted: accountStatus.markDeleted },
    storage,
  ))
  manager.events.addSilentRenewError(() => sessionLost())
}
