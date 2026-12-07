// @vitest-environment node
import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { parseEnv } from './env'

const AUTHORITY = 'http://localhost:8180/realms/forum'

test('accepts an absolute URL as the OIDC authority', () => {
  expect(parseEnv({ VITE_OIDC_AUTHORITY: AUTHORITY })).toEqual({ VITE_OIDC_AUTHORITY: AUTHORITY })
})

test('ignores variables the app does not declare', () => {
  expect(parseEnv({ VITE_OIDC_AUTHORITY: AUTHORITY, MODE: 'test', DEV: true })).toEqual({
    VITE_OIDC_AUTHORITY: AUTHORITY,
  })
})

test('names the variable that is missing', () => {
  expect(() => parseEnv({})).toThrow(/VITE_OIDC_AUTHORITY/)
})

test('rejects an empty value', () => {
  expect(() => parseEnv({ VITE_OIDC_AUTHORITY: '' })).toThrow(/VITE_OIDC_AUTHORITY/)
})

test('rejects a value that is not a URL', () => {
  expect(() => parseEnv({ VITE_OIDC_AUTHORITY: '/realms/forum' })).toThrow(/VITE_OIDC_AUTHORITY/)
})

test('the error points at the file that documents the variables', () => {
  expect(() => parseEnv({})).toThrow(/\.env\.development/)
})

test('.env.development, the file `pnpm dev` loads, satisfies the schema', () => {
  const text = readFileSync(new URL('../../.env.development', import.meta.url), 'utf8')
  const raw = Object.fromEntries(
    text
      .split('\n')
      .map((line) => line.trim())
      .filter((line) => line && !line.startsWith('#'))
      .map((line) => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1)]),
  )
  expect(() => parseEnv(raw)).not.toThrow()
})
