export const RENEW_WINDOW_SECONDS = 60

export type StoredUser = { access_token: string; expires_at?: number }

type Deps = {
  /** The user held by the OIDC library, or null when nobody is logged in. */
  getUser: () => Promise<StoredUser | null>
  /** Asks the identity provider for a new access token with the refresh token. */
  renew: () => Promise<StoredUser | null>
  /** Milliseconds since the epoch. */
  now: () => number
}

/**
 * The access token for the next API call: the one in storage, unless it has less than
 * `RENEW_WINDOW_SECONDS` left, in which case the call waits for a renewed one.
 */
export function createTokenSource({ getUser, renew, now }: Deps) {
  let renewing: Promise<StoredUser | null> | null = null

  return async function accessToken(): Promise<string | undefined> {
    const user = await getUser()
    if (!user) return undefined
    const secondsLeft = user.expires_at === undefined ? Infinity : user.expires_at - now() / 1000
    if (secondsLeft >= RENEW_WINDOW_SECONDS) return user.access_token

    renewing ??= renew().finally(() => {
      renewing = null
    })
    return (await renewing)?.access_token
  }
}
