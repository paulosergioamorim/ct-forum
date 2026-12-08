import { canAccess, ROUTE_ROLES } from '@/features/auth'

type Content = { status: string; authorId?: string }

/**
 * "Remover (moderação)" is for a moderator on active content that is not theirs; their own content has the owner's
 * menu. `roles` and `viewerId` are the ones `getMe` answers.
 */
export function canRemoveContent(
  viewer: { id?: string; roles?: readonly string[] },
  content: Content,
): boolean {
  if (!canAccess(ROUTE_ROLES['/moderation'], viewer.roles ?? [])) return false
  if (content.status !== 'ACTIVE') return false
  return content.authorId !== viewer.id
}
