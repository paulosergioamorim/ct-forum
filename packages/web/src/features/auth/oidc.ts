import { UserManager } from 'oidc-client-ts'
import { env } from '@/lib/env'
import { buildOidcSettings } from './oidcSettings'

export const userManager = new UserManager(
  buildOidcSettings(env.VITE_OIDC_AUTHORITY, window.location.origin, window.sessionStorage),
)
