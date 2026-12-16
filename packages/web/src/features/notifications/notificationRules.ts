import type { NotificationResponse } from '@/api/generated/types/NotificationResponse'
import { toProblem } from '@/lib/problem'
import { rateLimitMessage } from '@/lib/rateLimit'

export type NotificationTab = 'ALL' | 'UNREAD'

/** The tab the screen opens on, which its route loader also reads ahead. */
export const FIRST_TAB: NotificationTab = 'ALL'

export type CardKind = 'reply' | 'mention' | 'removed'

/** "@rafa_lima", or "Alguém" when the API sends no actor (the content is gone or the account is). */
function whoText(notification: NotificationResponse): string {
  return notification.actor ? `@${notification.actor.nickname}` : 'Alguém'
}

/** "@rafa_lima respondeu ao seu post", "@prof_helena mencionou você em um comentário". */
export function headlineText(notification: NotificationResponse): string {
  const who = whoText(notification)
  if (notification.type === 'MENTION') {
    const where = notification.sourceType === 'COMMENT' ? 'comentário' : 'post'
    return `${who} mencionou você em um ${where}`
  }
  const answered = notification.replyTo === 'COMMENT' ? 'comentário' : 'post'
  return `${who} respondeu ao seu ${answered}`
}

/** The icon and colour of the card: content that is no longer shown is "removed", whatever the type. */
export function cardKind(notification: NotificationResponse): CardKind {
  if (notification.status !== 'ACTIVE') return 'removed'
  return notification.type === 'MENTION' ? 'mention' : 'reply'
}

/** The excerpt line, or null when there is none to show. */
export function excerptText(notification: NotificationResponse): string | null {
  if (cardKind(notification) === 'removed') return null
  return notification.preview
}

/** "Não lidas (3)"; plain "Não lidas" until the count is known. */
export function unreadTabLabel(count: number | undefined): string {
  return count === undefined ? 'Não lidas' : `Não lidas (${count})`
}

/** What an empty tab says: its title and the sentence under it. */
export function emptyText(tab: NotificationTab): { title: string; sentence: string } {
  if (tab === 'UNREAD') return { title: 'Tudo em dia', sentence: 'Nenhuma notificação não lida.' }
  return { title: 'Nenhuma notificação', sentence: 'Respostas e menções aparecem aqui.' }
}

export const REMOVED_TEXT = '[conteúdo removido]'

const RATE_LIMIT_LEAD = 'Muitas consultas.'

/** What a failed first page says: the 429 sentence, else the `detail` of the answer. */
export function listErrorMessage(error: unknown): string {
  return rateLimitMessage(error, RATE_LIMIT_LEAD) ?? toProblem(error).detail
}

/** What a failed later page says, as a toast: the refusal itself. */
export function nextPageErrorMessage(error: unknown): string {
  return listErrorMessage(error)
}

const ACTION_RATE_LIMIT_LEAD = 'Muitas ações em pouco tempo.'

/** What a refused reading says, for one notification or for all of them. */
export function readFailureMessage(error: unknown): string {
  return rateLimitMessage(error, ACTION_RATE_LIMIT_LEAD) ?? toProblem(error).detail
}
