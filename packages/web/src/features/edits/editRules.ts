import { toProblem } from '@/lib/problem'

export const TITLE_MIN = 3
export const TITLE_MAX = 150
export const POST_BODY_MAX = 10000
export const COMMENT_MAX = 5000

export type PostDraft = { title: string; body: string }

export type PostEdit = {
  /** The fields that differ from the post, the only ones sent. */
  changes: { title?: string; body?: string }
  /** "Salvar" is enabled: something changed. */
  canSave: boolean
  /** What stops the save, shown when the user tries; null when the draft can be sent. */
  error: string | null
}

/** The rules of editing a post: 3-150 characters of title, up to 10000 of body, and only what changed is sent. */
export function checkPostEdit(draft: PostDraft, original: PostDraft): PostEdit {
  const title = draft.title.trim()
  const changes: PostEdit['changes'] = {}
  if (title !== original.title.trim()) changes.title = title
  if (draft.body !== original.body) changes.body = draft.body
  const canSave = Object.keys(changes).length > 0
  let error: string | null = null
  if (title.length < TITLE_MIN || title.length > TITLE_MAX) {
    error = `O título precisa ter de ${TITLE_MIN} a ${TITLE_MAX} caracteres.`
  } else if (draft.body.length > POST_BODY_MAX) {
    error = `No máximo ${POST_BODY_MAX} caracteres.`
  }
  return { changes, canSave, error }
}

export type CommentEdit = { canSave: boolean; error: string | null }

/** The rules of editing a comment: 1-5000 characters, and "Salvar" only for a text that changed. */
export function checkCommentEdit(draft: string, original: string): CommentEdit {
  const empty = draft.trim().length === 0
  return {
    canSave: !empty && draft !== original,
    error: draft.length > COMMENT_MAX ? `No máximo ${COMMENT_MAX} caracteres.` : null,
  }
}

export type EditFailure = {
  text: string
  /** The content is no longer `ACTIVE`: the item is reloaded to its removed state. */
  removed: boolean
}

/** What the user reads when an edit or a delete is refused. */
export function editFailure(error: unknown): EditFailure {
  const problem = toProblem(error)
  if (problem.code === 'edit_window_closed') {
    return { text: 'O prazo de 15 minutos para editar terminou.', removed: false }
  }
  if (problem.code === 'content_removed') {
    return { text: 'Este conteúdo foi apagado ou removido.', removed: true }
  }
  return { text: problem.detail, removed: false }
}
