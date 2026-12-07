type Node = { id: string; replies?: Node[] }
type Pages<T> = { pages: { items: T[]; nextCursor?: string | null }[]; pageParams?: unknown[] }

function withReply<T extends Node>(item: T, parentId: string, reply: T): T {
  if (item.id === parentId) return { ...item, replies: [...(item.replies ?? []), reply] }
  if (!item.replies?.length) return item
  const replies = item.replies.map((child) => withReply(child as T, parentId, reply))
  return replies.some((child, i) => child !== item.replies?.[i]) ? { ...item, replies } : item
}

/**
 * The cached comment pages with the new `comment` in them, without a refetch. A root goes at the end of the
 * last loaded page (its `nextCursor` is kept, so roots not loaded yet still come after it); a reply goes at
 * the end of the `replies` of its parent, at any depth.
 */
export function addComment<T extends Node>(
  data: Pages<T> | undefined,
  comment: T,
  parentId: string | null | undefined,
): Pages<T> | undefined {
  if (!data || data.pages.length === 0) return data
  if (!parentId) {
    const last = data.pages.length - 1
    return {
      ...data,
      pages: data.pages.map((page, i) => (i === last ? { ...page, items: [...page.items, comment] } : page)),
    }
  }
  return {
    ...data,
    pages: data.pages.map((page) => ({
      ...page,
      items: page.items.map((root) => withReply(root, parentId, comment)),
    })),
  }
}

/** The post with one more comment in its `commentCount`. */
export function countComment<T extends { commentCount: number }>(post: T | undefined): T | undefined {
  return post ? { ...post, commentCount: post.commentCount + 1 } : post
}

/**
 * The roots of every loaded page, each id once. `addComment` puts a new root at the end of the last loaded
 * page while the server's next page can bring the same comment back; the first copy stays.
 */
export function uniqueById<T extends { id: string }>(items: T[]): T[] {
  const seen = new Set<string>()
  return items.filter((item) => !seen.has(item.id) && seen.add(item.id))
}
