import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { REASONS } from '@/features/reports'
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
