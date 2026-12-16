import { parseAsString, parseAsStringLiteral } from 'nuqs'

export const FEED_SORTS = ['new', 'top', 'hot'] as const
export type FeedSort = (typeof FEED_SORTS)[number]

/** `?cat=<slug>&sort=`: read by the Feed and by its route loader. */
export const feedChoiceParsers = {
  cat: parseAsString,
  sort: parseAsStringLiteral(FEED_SORTS).withDefault('new'),
}

export const SORT_LABELS: Record<FeedSort, string> = { new: 'Novos', top: 'Top', hot: 'Em alta' }

type Category = { id: string; slug: string; name: string }

/** The category of `?cat=<slug>`; an unknown slug is "Todas" (undefined), never an error. */
export function categoryOfSlug<T extends Category>(
  categories: readonly T[],
  slug: string | null,
): T | undefined {
  return slug ? categories.find((category) => category.slug === slug) : undefined
}

/**
 * The query of `listPosts` for a choice. `period` is never sent, so "Top" is the API's default `week` (AD-071); `limit`
 * is the page size.
 */
export function feedQuery(choice: { categoryId?: string; sort: FeedSort }, cursor?: string, limit = 20) {
  return { categoryId: choice.categoryId, sort: choice.sort, cursor, limit }
}

export function commentsLabel(count: number): string {
  return count === 1 ? '1 comentário' : `${count} comentários`
}

export function attachmentsLabel(count: number): string {
  return count === 1 ? '1 anexo' : `${count} anexos`
}

const TONES = ['bg-cat-1', 'bg-cat-2', 'bg-cat-3', 'bg-cat-4', 'bg-cat-5'] as const

/** A category keeps one header tone, chosen from its slug, so it looks the same on every screen. */
export function categoryTone(slug: string): (typeof TONES)[number] {
  let hash = 0
  for (const char of slug) hash = (hash * 31 + char.charCodeAt(0)) >>> 0
  return TONES[hash % TONES.length] ?? TONES[0]
}
