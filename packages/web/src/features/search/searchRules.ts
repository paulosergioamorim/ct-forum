import { searchPostsQueryQSchema } from '@/api/generated/zod/searchPostsSchema'

export type SearchState =
  | { kind: 'initial' }
  | { kind: 'invalid'; title: string }
  | { kind: 'ready'; q: string }

export const INVALID_LENGTH_SENTENCE = 'A busca precisa de 2 a 100 caracteres.'

/** What the screen does with the text of `?q=`: nothing to search yet, a text the API would refuse, or a search. */
export function searchStateOf(raw: string | null): SearchState {
  const q = (raw ?? '').trim()
  if (q === '') return { kind: 'initial' }
  if (searchPostsQueryQSchema.safeParse(q).success) return { kind: 'ready', q }
  return { kind: 'invalid', title: q.length < 2 ? 'Mais uma letra' : 'Busca longa demais' }
}

/** The value of `?q=` for a submitted field: trimmed, and absent when nothing is left. */
export function queryOfSubmit(raw: string): string | null {
  const q = raw.trim()
  return q === '' ? null : q
}
