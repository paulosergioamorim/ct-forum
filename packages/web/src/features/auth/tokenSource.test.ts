import { expect, test, vi } from 'vitest'
import { createTokenSource } from './tokenSource'

const NOW_MS = 1_000_000_000_000
const nowSeconds = NOW_MS / 1000

function setup(secondsLeft: number) {
  const renew = vi.fn().mockResolvedValue({ access_token: 'new', expires_at: nowSeconds + 300 })
  const accessToken = createTokenSource({
    getUser: async () => ({ access_token: 'old', expires_at: nowSeconds + secondsLeft }),
    renew,
    now: () => NOW_MS,
  })
  return { accessToken, renew }
}

test('with 29 seconds left the call waits for the renewed token', async () => {
  const { accessToken, renew } = setup(29)
  expect(await accessToken()).toBe('new')
  expect(renew).toHaveBeenCalledOnce()
})

test('with 120 seconds left the stored token is used and nothing is renewed', async () => {
  const { accessToken, renew } = setup(120)
  expect(await accessToken()).toBe('old')
  expect(renew).not.toHaveBeenCalled()
})

test('with exactly 60 seconds left the token is still used', async () => {
  const { accessToken, renew } = setup(60)
  expect(await accessToken()).toBe('old')
  expect(renew).not.toHaveBeenCalled()
})

test('two calls at once share one renewal', async () => {
  const { accessToken, renew } = setup(5)
  expect(await Promise.all([accessToken(), accessToken()])).toEqual(['new', 'new'])
  expect(renew).toHaveBeenCalledOnce()
})

test('nobody logged in gives no token', async () => {
  const accessToken = createTokenSource({ getUser: async () => null, renew: vi.fn(), now: () => NOW_MS })
  expect(await accessToken()).toBeUndefined()
})
