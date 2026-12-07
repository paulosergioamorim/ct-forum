export type Voted = { score: number; myVote: number }

type Votable = { id: string; score: number; myVote: number }
type Comment = Votable & { replies?: Comment[] }
type Pages<T> = { pages: { items: T[] }[]; pageParams?: unknown[] }

/** The item with `id` carries the server's `score` and `myVote`; any other item is returned as it was. */
export function withVote<T extends Votable>(item: T, id: string, vote: Voted): T {
  return item.id === id ? { ...item, score: vote.score, myVote: vote.myVote } : item
}

/** The pages of the Feed (flat posts) with the vote applied to the post `id`. */
export function applyVoteToPages<T extends Votable>(
  data: Pages<T> | undefined,
  id: string,
  vote: Voted,
): Pages<T> | undefined {
  if (!data) return data
  return {
    ...data,
    pages: data.pages.map((page) => ({ ...page, items: page.items.map((item) => withVote(item, id, vote)) })),
  }
}

function inTree<T extends Comment>(comment: T, id: string, vote: Voted): T {
  const voted = withVote(comment, id, vote)
  return comment.replies
    ? { ...voted, replies: comment.replies.map((reply) => inTree(reply as T, id, vote)) }
    : voted
}

/** The pages of the comments (roots with nested `replies`) with the vote applied to the comment `id`, at any depth. */
export function applyVoteToTree<T extends Comment>(
  data: Pages<T> | undefined,
  id: string,
  vote: Voted,
): Pages<T> | undefined {
  if (!data) return data
  return {
    ...data,
    pages: data.pages.map((page) => ({ ...page, items: page.items.map((root) => inTree(root, id, vote)) })),
  }
}
