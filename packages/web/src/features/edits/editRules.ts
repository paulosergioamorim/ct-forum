import { toProblem } from '@/lib/problem'

export type PostDraft = { title: string; body: string }

export type PostEdit = {
  /** The fields that differ from the post, the only ones sent. */
  changes: { title?: string; body?: string }
  /** "Salvar" is enabled: something changed. */
  canSave: boolean
}

/** Only what changed is sent: the title is compared without the blanks around it, the body as it is. */
export function changesOfPost(draft: PostDraft, original: PostDraft): PostEdit {
  const title = draft.title.trim()
  const changes: PostEdit['changes'] = {}
  if (title !== original.title.trim()) changes.title = title
  if (draft.body !== original.body) changes.body = draft.body
  return { changes, canSave: Object.keys(changes).length > 0 }
}

/** "Salvar" of a comment works only for a text with something besides blanks that changed. */
export function canSaveComment(draft: string, original: string): boolean {
  return draft.trim().length > 0 && draft !== original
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
