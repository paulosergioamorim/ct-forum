import { ResponseError } from '@/api/client'

/** "<lead> Tente de novo em N segundos." for a 429, N read from `Retry-After`; undefined for any other error. */
export function rateLimitMessage(error: unknown, lead: string): string | undefined {
  if (!ResponseError.is(error) || error.status !== 429) return undefined
  const seconds = Number(error.headers.get('Retry-After'))
  if (!Number.isInteger(seconds) || seconds < 1) return `${lead} Tente de novo em instantes.`
  return `${lead} Tente de novo em ${seconds} ${seconds === 1 ? 'segundo' : 'segundos'}.`
}
