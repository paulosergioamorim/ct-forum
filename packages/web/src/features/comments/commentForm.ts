import { toProblem } from '@/lib/problem'

export const COMMENT_MAX = 5000
export const TOO_LONG_MESSAGE = 'No máximo 5000 caracteres.'

/** The send button works only with something besides blanks. */
export function canSend(text: string): boolean {
  return text.trim().length > 0
}

/** The sentence that stops a comment before it is sent, or `null` when it can go. */
export function validateComment(text: string): string | null {
  return text.length > COMMENT_MAX ? TOO_LONG_MESSAGE : null
}

/** The sentence the composer shows for a refused `createComment`. */
export function commentRefusal(error: unknown): string {
  const problem = toProblem(error)
  if (problem.status === 422 && problem.code === 'max_depth_exceeded')
    return 'As respostas chegam até o nível 6.'
  if (problem.status === 409 && problem.code === 'content_removed')
    return 'Este conteúdo foi apagado ou removido.'
  if (problem.status === 403) return 'Você não pode comentar agora.'
  if (problem.status === 429) return 'Muitos comentários em pouco tempo. Tente de novo em instantes.'
  if (problem.status === 400 && problem.code === 'validation_failed') {
    return problem.errors?.[0]?.detail ?? problem.detail
  }
  return problem.detail
}
