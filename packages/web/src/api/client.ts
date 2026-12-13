import { client, ResponseError } from '@/api/generated/.kubb/client'
import { env } from '@/lib/env'
import { createReauthGuard } from '@/lib/reauthGuard'

export * from '@/api/generated/.kubb/client'

type Session = {
  accessToken: () => Promise<string | undefined>
  /** Ends the stored session and starts the login. Called at most once per login attempt. */
  restartLogin: () => void
  /** The API erased this account: a new login would not help, so the session is left as it is. */
  accountDeleted: () => void
}

function isDeletedAccount(data: unknown) {
  return (data as { code?: unknown } | null | undefined)?.code === 'account_deleted'
}

/**
 * Wires the shared client to the session. Called once, before the first render. Returns
 * `sessionLost`, for anything else that finds the session unusable (a refused renewal): it sends
 * the visitor to the login once, and does nothing while the last attempt has not been answered.
 */
export function configureClient(
  { accessToken, restartLogin, accountDeleted }: Session,
  storage: Storage = window.sessionStorage,
) {
  const guard = createReauthGuard(storage)
  client.setConfig({ baseURL: env.VITE_BACKEND_URL, auth: () => accessToken() })
  client.interceptors.response.use((result) => {
    if (result.status < 400) guard.succeeded()
    return result
  })
  const sessionLost = () => {
    if (guard.tryRedirect()) restartLogin()
  }
  client.interceptors.error.use((error) => {
    if (!ResponseError.is(error) || error.status !== 401) return
    if (isDeletedAccount(error.data)) accountDeleted()
    else sessionLost()
  })
  return { sessionLost }
}
