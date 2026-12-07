import { createReauthGuard } from '../lib/reauthGuard'
import { client, ResponseError } from './generated/.kubb/client'

export * from './generated/.kubb/client'

type Session = {
  accessToken: () => Promise<string | undefined>
  /** Called once when a 401 says the stored session is no good; ends it and starts the login. */
  restartLogin: () => void
}

/** Wires the shared client to the session. Called once, before the first render. */
export function configureClient(
  { accessToken, restartLogin }: Session,
  storage: Storage = window.sessionStorage,
) {
  const guard = createReauthGuard(storage)
  client.setConfig({ baseURL: window.location.origin, auth: () => accessToken() })
  client.interceptors.response.use((result) => {
    if (result.status < 400) guard.succeeded()
    return result
  })
  client.interceptors.error.use((error) => {
    if (ResponseError.is(error) && error.status === 401 && guard.tryRedirect()) restartLogin()
  })
}
