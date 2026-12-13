/**
 * Whether the API said this account was erased. Kept in memory only: after a reload the first call
 * says it again.
 */
function createAccountStatus() {
  let deleted = false
  const listeners = new Set<() => void>()
  return {
    isDeleted: () => deleted,
    markDeleted() {
      deleted = true
      for (const listener of listeners) listener()
    },
    subscribe(listener: () => void) {
      listeners.add(listener)
      return () => {
        listeners.delete(listener)
      }
    },
  }
}

export const accountStatus = createAccountStatus()
