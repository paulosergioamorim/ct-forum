import { toProblem } from '@/lib/problem'

export const DETAILS_MAX = 300

export type ReportReason = 'SPAM' | 'OFFENSIVE' | 'OFF_TOPIC' | 'OTHER'

/** The four reasons of the report sheet, in the order the prototype draws them. */
export const REASONS: readonly { value: ReportReason; label: string; hint: string }[] = [
  { value: 'SPAM', label: 'Spam', hint: 'propaganda ou conteúdo repetido' },
  { value: 'OFFENSIVE', label: 'Ofensivo', hint: 'ataque, assédio ou discriminação' },
  { value: 'OFF_TOPIC', label: 'Fora do assunto', hint: 'não pertence a esta categoria' },
  { value: 'OTHER', label: 'Outro', hint: 'explique nos detalhes' },
]

export const NO_REASON_MESSAGE = 'Escolha um motivo para enviar.'

/** The message of a form that cannot be sent yet, or `null` when it can. */
export function validate(form: { reason: ReportReason | null }): string | null {
  return form.reason ? null : NO_REASON_MESSAGE
}

export function clampDetails(details: string): string {
  return details.slice(0, DETAILS_MAX)
}

/** The sentence the sheet shows for a refused report (AD-071 for the repeated one). */
export function reportErrorMessage(error: unknown): string {
  const problem = toProblem(error)
  if (problem.status === 409 && problem.code === 'already_reported') return 'Você já denunciou isto.'
  if (problem.status === 429) return 'Muitas denúncias em pouco tempo. Tente de novo em 2 minutos.'
  if (problem.status === 403) return 'Você não pode denunciar agora.'
  return problem.detail
}
