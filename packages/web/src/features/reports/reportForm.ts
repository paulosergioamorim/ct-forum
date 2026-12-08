import { zodResolver } from '@hookform/resolvers/zod'
import type { Resolver } from 'react-hook-form'
import type * as z from 'zod/mini'
import { reportRequestSchema } from '@/api/generated/zod/reportRequestSchema'
import { maxLengthOf, sentencesOf } from '@/lib/formMessages'
import { toProblem } from '@/lib/problem'

/** The form of the report sheet is the generated body of `reportPost` and `reportComment` (AD-081). */
export type ReportValues = z.infer<typeof reportRequestSchema>
export type ReportReason = ReportValues['reason']

export const DETAILS_MAX = maxLengthOf(reportRequestSchema.shape.details)

export const NO_REASON_MESSAGE = 'Escolha um motivo para enviar.'

/** `details` is stopped by the field itself at its maximum; the schema still refuses a longer one. */
export const reportResolver: Resolver<ReportValues> = zodResolver(reportRequestSchema, {
  error: sentencesOf({
    reason: { invalid_value: NO_REASON_MESSAGE, invalid_type: NO_REASON_MESSAGE },
    details: { too_big: (issue) => `No máximo ${issue.maximum} caracteres.` },
  }),
})

/** The four reasons of the report sheet, in the order the prototype draws them. */
export const REASONS: readonly { value: ReportReason; label: string; hint: string }[] = [
  { value: 'SPAM', label: 'Spam', hint: 'propaganda ou conteúdo repetido' },
  { value: 'OFFENSIVE', label: 'Ofensivo', hint: 'ataque, assédio ou discriminação' },
  { value: 'OFF_TOPIC', label: 'Fora do assunto', hint: 'não pertence a esta categoria' },
  { value: 'OTHER', label: 'Outro', hint: 'explique nos detalhes' },
]

/** The sentence the sheet shows for a refused report (AD-071 for the repeated one). */
export function reportErrorMessage(error: unknown): string {
  const problem = toProblem(error)
  if (problem.status === 409 && problem.code === 'already_reported') return 'Você já denunciou isto.'
  if (problem.status === 429) return 'Muitas denúncias em pouco tempo. Tente de novo em 2 minutos.'
  if (problem.status === 403) return 'Você não pode denunciar agora.'
  return problem.detail
}
