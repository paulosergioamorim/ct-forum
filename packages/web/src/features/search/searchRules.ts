import { ResponseError } from '@/api/client'
import { searchPostsQueryQSchema } from '@/api/generated/zod/searchPostsSchema'
import { lengthLimitsOf, maxLengthOf } from '@/lib/formMessages'
import { toProblem } from '@/lib/problem'

export type SearchState =
  | { kind: 'initial' }
  | { kind: 'invalid'; title: string }
  | { kind: 'ready'; q: string }

const limits = lengthLimitsOf(searchPostsQueryQSchema)
export const QUERY_MAX = maxLengthOf(searchPostsQueryQSchema)
export const INVALID_LENGTH_SENTENCE = `A busca precisa de ${limits.min} a ${limits.max} caracteres.`

/** What the screen does with the text of `?q=`: nothing to search yet, a text the API would refuse, or a search. */
export function searchStateOf(raw: string | null): SearchState {
  const q = (raw ?? '').trim()
  if (q === '') return { kind: 'initial' }
  if (searchPostsQueryQSchema.safeParse(q).success) return { kind: 'ready', q }
  return { kind: 'invalid', title: q.length < (limits.min ?? 0) ? 'Mais uma letra' : 'Busca longa demais' }
}

/** The value of `?q=` for a submitted field: trimmed, and absent when nothing is left. */
export function queryOfSubmit(raw: string): string | null {
  const q = raw.trim()
  return q === '' ? null : q
}

/** "Muitas buscas. Tente de novo em N segundos." for a 429, read from `Retry-After`; undefined for any other error. */
export function rateLimitMessage(error: unknown): string | undefined {
  if (!ResponseError.is(error) || error.status !== 429) return undefined
  const seconds = Number(error.headers.get('Retry-After'))
  if (!Number.isInteger(seconds) || seconds < 1) return 'Muitas buscas. Tente de novo em instantes.'
  return `Muitas buscas. Tente de novo em ${seconds} ${seconds === 1 ? 'segundo' : 'segundos'}.`
}

/** What a failed first page says: the 429 sentence, else the `detail` of the answer. */
export function searchErrorMessage(error: unknown): string {
  return rateLimitMessage(error) ?? toProblem(error).detail
}

/** What a failed later page says, under the cards already shown. */
export function nextPageErrorMessage(error: unknown): string {
  return rateLimitMessage(error) ?? 'Não foi possível carregar mais posts.'
}
