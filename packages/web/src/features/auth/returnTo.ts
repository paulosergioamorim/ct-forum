/** Where the visitor was going when the login started; `/` when the state says nothing. */
export function returnToOf(state: unknown): string {
  const value = (state as { returnTo?: unknown } | null | undefined)?.returnTo
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/'
}
