/** Replies stop at this depth: the API answers 422 `max_depth_exceeded` past it. */
export const MAX_DEPTH = 6

/** A reply is offered only where the API will take one. */
export function canReply(depth: number): boolean {
  return depth < MAX_DEPTH
}

/** The indent level of a comment: roots (depth 1) are at 0, and levels past 2 keep the indent of level 2. */
export function indentLevel(depth: number): 0 | 1 | 2 {
  return Math.min(Math.max(depth - 1, 0), 2) as 0 | 1 | 2
}

/** The tree as the rows the screen draws: each comment, then its replies, depth first. */
export function flatten<T extends { replies?: T[] }>(roots: readonly T[]): T[] {
  return roots.flatMap((comment) => [comment, ...flatten(comment.replies ?? [])])
}

type Status = 'ACTIVE' | 'DELETED_BY_AUTHOR' | 'REMOVED_BY_MODERATOR'

/** What replaces the text of content that is no longer shown; null while it is `ACTIVE`. */
export function placeholderOf(status: Status): string | null {
  if (status === 'DELETED_BY_AUTHOR') return '[apagado pelo autor]'
  if (status === 'REMOVED_BY_MODERATOR') return '[removido pela moderação]'
  return null
}

type Author = { id: string } | null

/** "autor" for the post's author, "você" for the viewer; both can apply. */
export function badgesOf(author: Author, postAuthorId: string | undefined, viewerId: string | undefined) {
  return {
    isPostAuthor: author !== null && author.id === postAuthorId,
    isMine: author !== null && author.id === viewerId,
  }
}

export function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1).replace('.0', '')} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.0', '')} MB`
}
