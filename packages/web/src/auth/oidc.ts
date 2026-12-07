import { UserManager } from 'oidc-client-ts'
import { buildOidcSettings } from './oidcSettings'

export const userManager = new UserManager(
  buildOidcSettings(import.meta.env.VITE_OIDC_AUTHORITY, window.location.origin, window.sessionStorage),
)
