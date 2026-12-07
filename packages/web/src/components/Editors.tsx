import { useState } from 'react'
import { useEdits } from '@/api/edits'
import { Button } from '@/components/ui/button'
import { checkCommentEdit, checkPostEdit } from '@/lib/editRules'

const FIELD = 'border-2 border-foreground bg-background px-3 py-2.5 text-[15px] font-medium text-foreground'

function Failure({ text }: { text: string | null }) {
  if (!text) return null
  return (
    <p
      role="alert"
      className="border border-border bg-highlight px-3 py-2 font-mono text-[13px] font-bold text-highlight-foreground"
    >
      {text}
    </p>
  )
}

function Actions({
  canSave,
  pending,
  onSave,
  onCancel,
}: {
  canSave: boolean
  pending: boolean
  onSave: () => void
  onCancel: () => void
}) {
  return (
    <div className="flex gap-2.5">
      <Button variant="primary" disabled={!canSave || pending} onClick={onSave}>
        Salvar
      </Button>
      <Button onClick={onCancel}>Cancelar</Button>
    </div>
  )
}

/** Title and body of the viewer's post as fields; only what changed is sent. */
export function PostEditor({
  id,
  title,
  body,
  onDone,
}: {
  id: string
  title: string
  body: string
  onDone: () => void
}) {
  const [draft, setDraft] = useState({ title, body })
  const [message, setMessage] = useState<string | null>(null)
  const edits = useEdits('post', id, setMessage)
  const check = checkPostEdit(draft, { title, body })

  function save() {
    if (check.error) {
      setMessage(check.error)
      return
    }
    setMessage(null)
    edits.savePost(check.changes, onDone)
  }

  return (
    <div className="flex flex-col gap-3">
      <label className="flex flex-col gap-1.5 text-[13px] font-semibold">
        Título
        <input
          value={draft.title}
          onChange={(event) => setDraft({ ...draft, title: event.target.value })}
          className={FIELD}
        />
      </label>
      <label className="flex flex-col gap-1.5 text-[13px] font-semibold">
        Texto
        <textarea
          rows={8}
          value={draft.body}
          onChange={(event) => setDraft({ ...draft, body: event.target.value })}
          className={FIELD}
        />
      </label>
      <Failure text={message} />
      <Actions canSave={check.canSave} pending={edits.pending} onSave={save} onCancel={onDone} />
    </div>
  )
}

/** The body of the viewer's comment as a field. */
export function CommentEditor({ id, body, onDone }: { id: string; body: string; onDone: () => void }) {
  const [draft, setDraft] = useState(body)
  const [message, setMessage] = useState<string | null>(null)
  const edits = useEdits('comment', id, setMessage)
  const check = checkCommentEdit(draft, body)

  function save() {
    if (check.error) {
      setMessage(check.error)
      return
    }
    setMessage(null)
    edits.saveComment(draft, onDone)
  }

  return (
    <div className="flex flex-col gap-3 pb-2">
      <textarea
        aria-label="Editar comentário"
        rows={4}
        value={draft}
        onChange={(event) => setDraft(event.target.value)}
        className={FIELD}
      />
      <Failure text={message} />
      <Actions canSave={check.canSave} pending={edits.pending} onSave={save} onCancel={onDone} />
    </div>
  )
}
