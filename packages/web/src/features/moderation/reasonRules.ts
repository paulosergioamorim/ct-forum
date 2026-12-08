export const REASON_MIN = 3
export const REASON_MAX = 300
export const REASON_ERROR = 'Informe um motivo com 3 a 300 caracteres.'

/** The reason as it is sent (trimmed), or `null` when it is not 3 to 300 characters once trimmed. */
export function validReason(raw: string): string | null {
  const reason = raw.trim()
  return reason.length >= REASON_MIN && reason.length <= REASON_MAX ? reason : null
}
