import { type UserManagerSettings, WebStorageStateStore } from 'oidc-client-ts'

export function buildOidcSettings(authority: string, origin: string, storage: Storage): UserManagerSettings {
  return {
    authority,
    client_id: 'forum-web',
    redirect_uri: `${origin}/`,
    post_logout_redirect_uri: `${origin}/`,
    response_type: 'code',
    scope: 'openid',
    userStore: new WebStorageStateStore({ store: storage }),
    automaticSilentRenew: true,
  }
}
