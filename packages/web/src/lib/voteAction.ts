export type VoteValue = 1 | -1

/** What a click sends: `PUT` with the value, or `DELETE` when the click repeats the current vote. */
export type VoteAction = { method: 'PUT'; value: VoteValue } | { method: 'DELETE' }

/** `myVote` is 0, 1 or -1; clicking the value already held takes the vote back. */
export function voteAction(myVote: number, clicked: VoteValue): VoteAction {
  return myVote === clicked ? { method: 'DELETE' } : { method: 'PUT', value: clicked }
}

type Refusal = { status: number; code: string }

/** True when the refusal means the content is gone: the item is reloaded and shows its removed state. */
export function isContentRemoved(problem: Refusal): boolean {
  return problem.status === 409 && problem.code === 'content_removed'
}

/** The sentence for a refused vote; null when the item is reloaded instead of saying anything. */
export function voteRefusal(problem: Refusal): string | null {
  if (problem.status === 429) return 'Muitos votos em pouco tempo. Tente de novo em instantes.'
  if (problem.status === 403) return 'Você não pode votar agora.'
  if (isContentRemoved(problem)) return null
  return 'Não foi possível registrar o voto. Tente de novo.'
}
