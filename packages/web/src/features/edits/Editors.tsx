import { type Control, useForm, useWatch } from 'react-hook-form'
import { Button } from '@/components/ui/button'
import { type CommentValues, commentResolver, type PostValues, postResolver } from './editForms'
import { canSaveComment, changesOfPost } from './editRules'
import { useEdits } from './edits'

const FIELD = 'border-2 border-foreground bg-background px-3 py-2.5 text-[15px] font-medium text-foreground'

function FieldError({ message }: { message?: string }) {
  if (!message) return null
  return (
    <p
      role="alert"
      className="border border-border bg-highlight px-3 py-2 font-mono text-[13px] font-bold text-highlight-foreground"
    >
      {message}
    </p>
  )
}

function Actions({
  canSave,
  pending,
  onCancel,
}: {
  canSave: boolean
  pending: boolean
  onCancel: () => void
}) {
  return (
    <div className="flex gap-2.5">
      <Button type="submit" variant="primary" disabled={!canSave || pending}>
        Salvar
      </Button>
      <Button onClick={onCancel}>Cancelar</Button>
    </div>
  )
}

/** The buttons of the post editor: the only part that follows each keystroke, to enable "Salvar". */
function PostActions({
  control,
  original,
  pending,
  onCancel,
}: {
  control: Control<PostValues>
  original: { title: string; body: string }
  pending: boolean
  onCancel: () => void
}) {
  const [title, body] = useWatch({ control, name: ['title', 'body'] })
  const { canSave } = changesOfPost({ title: title ?? '', body: body ?? '' }, original)
  return <Actions canSave={canSave} pending={pending} onCancel={onCancel} />
}

function CommentActions({
  control,
  original,
  pending,
  onCancel,
}: {
  control: Control<CommentValues>
  original: string
  pending: boolean
  onCancel: () => void
}) {
  const body = useWatch({ control, name: 'body' })
  return <Actions canSave={canSaveComment(body, original)} pending={pending} onCancel={onCancel} />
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
  const original = { title, body }
  const { register, handleSubmit, control, formState } = useForm<PostValues>({
    resolver: postResolver,
    defaultValues: original,
  })
  const edits = useEdits('post', id)

  function save(values: PostValues) {
    const { changes, canSave } = changesOfPost(
      { title: values.title ?? '', body: values.body ?? '' },
      original,
    )
    if (!canSave || edits.pending) return
    edits.savePost(changes, onDone)
  }

  return (
    <form noValidate className="flex flex-col gap-3" onSubmit={handleSubmit(save)}>
      <label className="flex flex-col gap-1.5 text-[13px] font-semibold">
        Título
        <input {...register('title')} className={FIELD} />
      </label>
      <FieldError message={formState.errors.title?.message} />
      <label className="flex flex-col gap-1.5 text-[13px] font-semibold">
        Texto
        <textarea rows={8} {...register('body')} className={FIELD} />
      </label>
      <FieldError message={formState.errors.body?.message} />
      <PostActions control={control} original={original} pending={edits.pending} onCancel={onDone} />
    </form>
  )
}

/** The body of the viewer's comment as a field. */
export function CommentEditor({ id, body, onDone }: { id: string; body: string; onDone: () => void }) {
  const { register, handleSubmit, control, formState } = useForm<CommentValues>({
    resolver: commentResolver,
    defaultValues: { body },
  })
  const edits = useEdits('comment', id)

  function save(values: CommentValues) {
    if (!canSaveComment(values.body, body) || edits.pending) return
    edits.saveComment(values.body, onDone)
  }

  return (
    <form noValidate className="flex flex-col gap-3 pb-2" onSubmit={handleSubmit(save)}>
      <textarea aria-label="Editar comentário" rows={4} {...register('body')} className={FIELD} />
      <FieldError message={formState.errors.body?.message} />
      <CommentActions control={control} original={body} pending={edits.pending} onCancel={onDone} />
    </form>
  )
}
