import { expect, test } from 'vitest'
import { parseEnv } from './env'

test('accepts an absolute URL as the OIDC authority', () => {
  expect(parseEnv({ VITE_OIDC_AUTHORITY: 'http://localhost:8180/realms/forum' })).toEqual({
    VITE_OIDC_AUTHORITY: 'http://localhost:8180/realms/forum',
  })
})

test('names the variable that is missing', () => {
  expect(() => parseEnv({})).toThrow(/VITE_OIDC_AUTHORITY/)
})

test('rejects a value that is not a URL', () => {
  expect(() => parseEnv({ VITE_OIDC_AUTHORITY: '/realms/forum' })).toThrow(/VITE_OIDC_AUTHORITY/)
})
