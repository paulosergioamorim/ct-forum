import { expect, test } from 'vitest'
import { createReauthGuard } from './reauthGuard'

test('the first 401 may redirect, the second right after the new login may not', () => {
  const guard = createReauthGuard(window.sessionStorage)
  window.sessionStorage.clear()
  expect(guard.tryRedirect()).toBe(true)
  expect(guard.tryRedirect()).toBe(false)
})

test('an answered call lets the next 401 redirect again', () => {
  const guard = createReauthGuard(window.sessionStorage)
  window.sessionStorage.clear()
  guard.tryRedirect()
  guard.succeeded()
  expect(guard.tryRedirect()).toBe(true)
})
