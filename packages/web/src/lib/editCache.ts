type Pages<T> = { pages: { items: T[] }[]; pageParams?: unknown[] }
type Item = { id: string }
type Comment = Item & { replies?: Comment[] }

/** What an edit changes in a post, as the server answered it. */
export type PostPatch = { title: string | null; body: string | null; editedAt: string | null }
export type CommentPatch = { body: string | null; editedAt: string | null }

function patchItem<T extends Item>(item: T, id: string, patch: object): T {
  return item.id === id ? { ...item, ...patch } : item
}

/** The pages of the Feed with the post `id` patched; a feed item has no `body`, so only title and `editedAt` are set. */
export function applyPostEditToPages<T extends Item>(
  data: Pages<T> | undefined,
  id: string,
  patch: PostPatch,
): Pages<T> | undefined {
  if (!data) return data
  const visible = { title: patch.title, editedAt: patch.editedAt }
  return {
    ...data,
    pages: data.pages.map((page) => ({
      ...page,
      items: page.items.map((item) => patchItem(item, id, visible)),
    })),
  }
}

/** The post itself with the edit applied. */
export function applyPostEdit<T extends Item>(post: T | undefined, patch: PostPatch): T | undefined {
  return post ? { ...post, ...patch } : post
}

function inTree<T extends Comment>(comment: T, id: string, patch: object): T {
  const next = patchItem(comment, id, patch)
  return comment.replies
    ? { ...next, replies: comment.replies.map((reply) => inTree(reply as T, id, patch)) }
    : next
}

function mapTree<T extends Comment>(
  data: Pages<T> | undefined,
  id: string,
  patch: object,
): Pages<T> | undefined {
  if (!data) return data
  return {
    ...data,
    pages: data.pages.map((page) => ({ ...page, items: page.items.map((root) => inTree(root, id, patch)) })),
  }
}

/** The comment tree with the new text of the comment `id`, at any depth. */
export function applyCommentEdit<T extends Comment>(
  data: Pages<T> | undefined,
  id: string,
  patch: CommentPatch,
): Pages<T> | undefined {
  return mapTree(data, id, patch)
}

/** The comment tree with the comment `id` shown as deleted by its author; its replies stay. */
export function applyCommentDeleted<T extends Comment>(
  data: Pages<T> | undefined,
  id: string,
): Pages<T> | undefined {
  return mapTree(data, id, { status: 'DELETED_BY_AUTHOR', body: null })
}
