const KEY = 'forum.reauth'

/**
 * Allows one trip to the identity provider after a 401. The flag lives in `sessionStorage` so it
 * survives the redirect; the first answered call clears it. A 401 while it is set means the new
 * login did not help, so the page shows the error instead of looping.
 */
export function createReauthGuard(storage: Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>) {
  return {
    /** True once per login attempt: the caller may send the visitor to the identity provider. */
    tryRedirect(): boolean {
      if (storage.getItem(KEY)) return false
      storage.setItem(KEY, '1')
      return true
    },
    succeeded(): void {
      storage.removeItem(KEY)
    },
  }
}
