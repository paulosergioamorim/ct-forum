import { OidcClient } from 'oidc-client-ts'
import { expect, test } from 'vitest'
import { buildOidcSettings } from './oidcSettings'

test('the login request is Authorization Code with PKCE S256 for forum-web, without a secret', async () => {
  const authority = 'http://localhost:8180/realms/forum'
  const settings = buildOidcSettings(authority, 'http://localhost:5173', window.sessionStorage)
  const manager = new OidcClient({
    ...settings,
    metadata: { issuer: authority, authorization_endpoint: `${authority}/protocol/openid-connect/auth` },
  })
  const request = await manager.createSigninRequest({ state: { returnTo: '/posts/abc' } })
  const url = new URL(request.url)

  expect(url.origin + url.pathname).toBe(`${authority}/protocol/openid-connect/auth`)
  expect(url.searchParams.get('response_type')).toBe('code')
  expect(url.searchParams.get('client_id')).toBe('forum-web')
  expect(url.searchParams.get('code_challenge_method')).toBe('S256')
  expect(new URL(url.searchParams.get('redirect_uri') ?? '').origin).toBe('http://localhost:5173')
  expect(url.searchParams.has('client_secret')).toBe(false)
  expect(settings.client_secret).toBeUndefined()
})
