import { ResponseError } from '@/api/client'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { REASONS } from '@/features/reports'
import { toProblem } from '@/lib/problem'
import { relativeTime } from '@/lib/relativeTime'

const KIND_LABELS = { POST: 'Post', COMMENT: 'Comentário', USER: 'Usuário' } as const

export type ReasonChip = { label: string; count: number }

/** "Post · 2 denúncia(s)": the band of a case. */
export function bandText(report: ReportCaseResponse): string {
  return `${KIND_LABELS[report.targetType]} · ${report.reportCount} denúncia(s)`
}

/** The preview the API sends, or the sentence for content that is no longer shown (the API sends none then). */
export function previewText(report: ReportCaseResponse): string {
  if (report.preview) return report.preview
  if (report.targetStatus === 'DELETED_BY_AUTHOR') return 'Conteúdo apagado pelo autor.'
  return 'Conteúdo removido pela moderação.'
}

/** An open case whose content is already gone: the moderator can only open or dismiss it. */
export function isAlreadyRemoved(report: ReportCaseResponse): boolean {
  return report.status === 'OPEN' && report.targetStatus !== 'ACTIVE'
}

/** One chip per reason of the case, the most reported first and, on a tie, in the order of the report sheet. */
export function reasonChips(report: ReportCaseResponse): ReasonChip[] {
  const order = REASONS.map((reason) => reason.value as string)
  return Object.entries(report.reasons)
    .map(([reason, count]) => ({ reason, count }))
    .sort((a, b) => b.count - a.count || order.indexOf(a.reason) - order.indexOf(b.reason))
    .map(({ reason, count }) => ({ label: REASONS.find((r) => r.value === reason)?.label ?? reason, count }))
}

/** "última denúncia há 12 min" for an open case, "resolvida há 2 dias" for a resolved one. */
export function whenText(report: ReportCaseResponse): string {
  if (report.status === 'OPEN') return `última denúncia ${relativeTime(report.lastReportedAt)}`
  return `resolvida ${relativeTime(report.resolvedAt ?? report.lastReportedAt)}`
}

const OUTCOME_LABELS = { ACTIONED: 'conteúdo removido', DISMISSED: 'dispensada' } as const

/** The badge of a resolved case, or `null` for an open one. */
export function outcomeText(report: ReportCaseResponse): string | null {
  return report.resolution ? OUTCOME_LABELS[report.resolution] : null
}

/** What an empty tab says: its title and the sentence under it. */
export function emptyText(status: 'OPEN' | 'RESOLVED'): { title: string; sentence: string } {
  if (status === 'OPEN') return { title: 'Fila vazia', sentence: 'Nenhuma denúncia aberta. Bom trabalho.' }
  return { title: 'Nada resolvido ainda', sentence: 'As denúncias resolvidas aparecem aqui.' }
}

/** "<lead> Tente de novo em N segundos." for a 429, N read from `Retry-After`; undefined for any other error. */
export function rateLimitMessage(error: unknown, lead: string): string | undefined {
  if (!ResponseError.is(error) || error.status !== 429) return undefined
  const seconds = Number(error.headers.get('Retry-After'))
  if (!Number.isInteger(seconds) || seconds < 1) return `${lead} Tente de novo em instantes.`
  return `${lead} Tente de novo em ${seconds} ${seconds === 1 ? 'segundo' : 'segundos'}.`
}

const QUEUE_RATE_LIMIT_LEAD = 'Muitas consultas.'

/** What a failed first page says: the 429 sentence, else the `detail` of the answer. */
export function queueErrorMessage(error: unknown): string {
  return rateLimitMessage(error, QUEUE_RATE_LIMIT_LEAD) ?? toProblem(error).detail
}

/** What a failed later page says, under the cases already shown. */
export function nextPageErrorMessage(error: unknown): string {
  return rateLimitMessage(error, QUEUE_RATE_LIMIT_LEAD) ?? 'Não foi possível carregar mais denúncias.'
}

const ACTION_RATE_LIMIT_LEAD = 'Muitas ações em pouco tempo.'

export type ResolutionFailure = { text: string; refresh: 'now' | 'later' | 'none' }

/**
 * What a refused resolution says and how the lists follow: a case someone else resolved is read again the next time
 * a tab is shown (the card keeps its sentence), content that is already gone is read again now so the card says so.
 */
export function resolutionFailure(error: unknown): ResolutionFailure {
  const problem = toProblem(error)
  if (problem.status === 409 && problem.code === 'report_already_resolved') {
    return { text: 'Outra pessoa da moderação já resolveu esta denúncia.', refresh: 'later' }
  }
  if (problem.status === 409 && problem.code === 'content_removed') {
    return { text: 'O conteúdo já foi removido. Dispense a denúncia.', refresh: 'now' }
  }
  return { text: rateLimitMessage(error, ACTION_RATE_LIMIT_LEAD) ?? problem.detail, refresh: 'none' }
}

/** What a refused direct removal says; content that is already gone also reads the post and the comments again. */
export function removalFailure(error: unknown): { text: string; refresh: boolean } {
  const problem = toProblem(error)
  if (problem.status === 409 && problem.code === 'content_removed') {
    return { text: 'O conteúdo já foi removido.', refresh: true }
  }
  return { text: rateLimitMessage(error, ACTION_RATE_LIMIT_LEAD) ?? problem.detail, refresh: false }
}
