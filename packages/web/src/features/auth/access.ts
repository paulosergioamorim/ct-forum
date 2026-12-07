export type Role = 'STUDENT' | 'MODERATOR' | 'ADMIN'

/** Roles that open each guarded route (the Surface table of the plan). Everything else is open to any logged-in user. */
export const ROUTE_ROLES = {
  '/moderation': ['MODERATOR', 'ADMIN'],
  '/admin': ['ADMIN'],
} as const satisfies Record<string, readonly Role[]>

/** `roles` are the ones `getMe` answers, never the token's claims. */
export function canAccess(required: readonly string[], roles: readonly string[]): boolean {
  return required.some((role) => roles.includes(role))
}

export function areaName(required: readonly string[]): string {
  return required.length === 1 ? 'só para administradores' : 'só para moderadores e administradores'
}
