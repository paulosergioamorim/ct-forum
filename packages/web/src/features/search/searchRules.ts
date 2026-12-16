import { parseAsString } from 'nuqs'
import { searchPostsQueryQSchema } from '@/api/generated/zod/searchPostsSchema'
import { lengthLimitsOf, maxLengthOf } from '@/lib/formMessages'
import { toProblem } from '@/lib/problem'
import { rateLimitMessage } from '@/lib/rateLimit'

/** `?q=<text>&cat=<slug>`: read by the Search screen and by its route loader. */
export const searchParsers = { q: parseAsString, cat: parseAsString }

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

const SEARCH_RATE_LIMIT_LEAD = 'Muitas buscas.'

/** What a failed first page says: the 429 sentence, else the `detail` of the answer. */
export function searchErrorMessage(error: unknown): string {
  return rateLimitMessage(error, SEARCH_RATE_LIMIT_LEAD) ?? toProblem(error).detail
}

/** What a failed later page says, under the cards already shown. */
export function nextPageErrorMessage(error: unknown): string {
  return rateLimitMessage(error, SEARCH_RATE_LIMIT_LEAD) ?? 'Não foi possível carregar mais posts.'
}
