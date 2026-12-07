import { type Ref, useState } from 'react'
import { useSendComment } from '@/api/sendComment'
import { Button } from '@/components/ui/button'
import { SendIcon } from '@/components/ui/icons'
import { canSend, commentRefusal, validateComment } from '@/lib/commentForm'

export type ReplyTarget = { id: string; nickname: string }

type Props = {
  postId: string
  target: ReplyTarget | null
  onCancel: () => void
  /** Called after a comment is sent, so the page can drop the reply target. */
  onSent: () => void
  inputRef: Ref<HTMLTextAreaElement>
}

/** The composer of the Post screen: a root comment, or a reply while there is a target. */
export function CommentComposer({ postId, target, onCancel, onSent, inputRef }: Props) {
  const [text, setText] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const comment = useSendComment(postId)

  function send() {
    const invalid = validateComment(text)
    if (invalid) {
      setMessage(invalid)
      return
    }
    setMessage(null)
    comment.send(text.trim(), target?.id ?? null, {
      onSuccess: () => {
        setText('')
        onSent()
      },
      onError: (error) => setMessage(commentRefusal(error)),
    })
  }

  return (
    <form
      className="sticky bottom-0 z-10 -mx-4 -mb-4 mt-auto flex flex-col gap-2 border-t border-border bg-card px-4 pt-3 pb-3.5 lg:-mx-6 lg:-mb-6"
      onSubmit={(event) => {
        event.preventDefault()
        if (canSend(text) && !comment.pending) send()
      }}
    >
      {target && (
        <div className="flex items-center gap-2.5">
          <span className="flex-1 truncate font-mono text-[13px] font-bold">
            Respondendo a @{target.nickname}
          </span>
          <Button onClick={onCancel}>Cancelar</Button>
        </div>
      )}
      {message && (
        <p role="alert" className="font-mono text-xs font-bold text-destructive">
          {message}
        </p>
      )}
      <div className="flex items-center gap-2.5">
        <label htmlFor="comment-field" className="sr-only">
          Escreva um comentário
        </label>
        <textarea
          id="comment-field"
          ref={inputRef}
          rows={1}
          value={text}
          placeholder="Escreva um comentário…"
          onChange={(event) => setText(event.target.value)}
          className="h-12 min-w-0 flex-1 resize-none border-2 border-foreground bg-background px-3.5 py-2.5 text-[15px] font-medium"
        />
        <Button
          type="submit"
          variant="primary"
          aria-label="Enviar comentário"
          disabled={!canSend(text) || comment.pending}
          className="size-12 px-0 disabled:opacity-60"
        >
          <SendIcon />
        </Button>
      </div>
    </form>
  )
}
