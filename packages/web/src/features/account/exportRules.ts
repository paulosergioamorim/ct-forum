import { ResponseError } from '@/api/client'
import type { AccountExportResponse } from '@/api/generated/types/AccountExportResponse'
import { toProblem } from '@/lib/problem'

const LIMIT = 'Limite de 3 exportações seguidas.'

export function exportFileName(day: Date): string {
  const month = String(day.getMonth() + 1).padStart(2, '0')
  const date = String(day.getDate()).padStart(2, '0')
  return `forum-meus-dados-${day.getFullYear()}-${month}-${date}.json`
}

/** The lines of "Exportação pronta", in the order the screen shows them. */
export function exportCounts(data: AccountExportResponse): [string, number][] {
  return [
    ['Perfil', data.profile ? 1 : 0],
    ['Posts', data.posts.length],
    ['Comentários', data.comments.length],
    ['Votos', data.votes.length],
    ['Anexos', data.attachments.length],
    ['Denúncias feitas', data.reports.length],
    ['Notificações', data.notifications.length],
    ['Ações de moderação', data.moderationActions.length],
  ]
}

/** The toast of a refused export. The limit refills slowly, so the wait is said in minutes. */
export function exportRefusal(error: unknown): string {
  if (!ResponseError.is(error) || error.status !== 429) return toProblem(error).detail
  const seconds = Number(error.headers.get('Retry-After'))
  if (!Number.isInteger(seconds) || seconds < 1) return `${LIMIT} Tente de novo em instantes.`
  const minutes = Math.ceil(seconds / 60)
  return `${LIMIT} Tente de novo em ${minutes} ${minutes === 1 ? 'minuto' : 'minutos'}.`
}
