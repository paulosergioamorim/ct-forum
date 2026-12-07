import { beforeEach, expect, test, vi } from 'vitest'
import { startSession } from './session'

const removeUser = vi.fn()
const signinRedirect = vi.fn()
const signinSilent = vi.fn()
let renewError: () => void

const manager = {
  getUser: vi.fn(),
  signinSilent,
  removeUser,
  signinRedirect,
  events: {
    addSilentRenewError: (callback: () => void) => {
      renewError = callback
    },
  },
}

beforeEach(() => {
  window.sessionStorage.clear()
  removeUser.mockReset().mockResolvedValue(undefined)
  signinRedirect.mockReset()
  signinSilent.mockReset()
  manager.getUser.mockReset()
})

async function settle() {
  await new Promise((resolve) => setTimeout(resolve, 0))
}

test('a renewal the identity provider refuses clears the user and sends the visitor to the login, once', async () => {
  startSession(manager as never, () => '/posts/abc')
  renewError()
  await settle()
  expect(removeUser).toHaveBeenCalledOnce()
  expect(signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/posts/abc' } })

  renewError()
  await settle()
  expect(signinRedirect).toHaveBeenCalledOnce()
})

test('a renewal that fails while a call waits for the token also restarts the login', async () => {
  const stale = { access_token: 'old', expires_at: Date.now() / 1000 + 5 }
  manager.getUser.mockResolvedValue(stale)
  signinSilent.mockRejectedValue(new Error('invalid_grant'))
  startSession(manager as never, () => '/')
  const { getMe } = await import('../api/generated/clients/getMe')
  vi.stubGlobal('fetch', vi.fn())
  await expect(getMe()).rejects.toThrow()
  await settle()
  expect(signinRedirect).toHaveBeenCalledOnce()
  vi.unstubAllGlobals()
})
