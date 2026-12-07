// @vitest-environment node
import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { parseEnv } from './env'

const AUTHORITY = 'http://localhost:8180/realms/forum'
const BACKEND = 'http://localhost:8080'
const valid = { VITE_OIDC_AUTHORITY: AUTHORITY, VITE_BACKEND_URL: BACKEND }

test('accepts an absolute URL for the OIDC authority and for the backend', () => {
  expect(parseEnv(valid)).toEqual(valid)
})

test('ignores variables the app does not declare', () => {
  expect(parseEnv({ ...valid, MODE: 'test', DEV: true })).toEqual(valid)
})

test('names the variable that is missing', () => {
  expect(() => parseEnv({ VITE_BACKEND_URL: BACKEND })).toThrow(/VITE_OIDC_AUTHORITY/)
  expect(() => parseEnv({ VITE_OIDC_AUTHORITY: AUTHORITY })).toThrow(/VITE_BACKEND_URL/)
})

test('rejects an empty value', () => {
  expect(() => parseEnv({ ...valid, VITE_OIDC_AUTHORITY: '' })).toThrow(/VITE_OIDC_AUTHORITY/)
  expect(() => parseEnv({ ...valid, VITE_BACKEND_URL: '' })).toThrow(/VITE_BACKEND_URL/)
})

test('rejects a value that is not a URL', () => {
  expect(() => parseEnv({ ...valid, VITE_OIDC_AUTHORITY: '/realms/forum' })).toThrow(/VITE_OIDC_AUTHORITY/)
})

test.each(['/api', 'localhost:8080', 'ftp://api.forum.uni.edu.br'])(
  'rejects %s as the backend: it must be an absolute http or https URL',
  (value) => {
    expect(() => parseEnv({ ...valid, VITE_BACKEND_URL: value })).toThrow(/VITE_BACKEND_URL/)
  },
)

test.each(['https://api.forum.uni.edu.br', 'http://localhost:8080'])('accepts %s as the backend', (value) => {
  expect(parseEnv({ ...valid, VITE_BACKEND_URL: value }).VITE_BACKEND_URL).toBe(value)
})

test('removes the trailing slash of the backend, so no call goes to //api', () => {
  expect(parseEnv({ ...valid, VITE_BACKEND_URL: 'http://localhost:8080/' }).VITE_BACKEND_URL).toBe(BACKEND)
  expect(parseEnv({ ...valid, VITE_BACKEND_URL: 'https://api.forum.uni.edu.br//' }).VITE_BACKEND_URL).toBe(
    'https://api.forum.uni.edu.br',
  )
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
