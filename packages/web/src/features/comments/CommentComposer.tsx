import { zodResolver } from '@hookform/resolvers/zod'
import { motion } from 'motion/react'
import type { Ref } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import * as z from 'zod/mini'
import { createCommentRequestSchema } from '@/api/generated/zod/createCommentRequestSchema'
import { Button } from '@/components/ui/button'
import { SendIcon } from '@/components/ui/icons'
import { fieldClass, fieldErrorClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { sentencesOf } from '@/lib/formMessages'
import { ENTER } from '@/lib/motion'
import { notify } from '@/lib/notify'
import { canSend, commentRefusal } from './commentForm'
import { useSendComment } from './sendComment'

export type ReplyTarget = { id: string; nickname: string }

type Props = {
  postId: string
  target: ReplyTarget | null
  onCancel: () => void
  /** Called after a comment is sent, so the page can drop the reply target. */
  onSent: () => void
  inputRef: Ref<HTMLTextAreaElement>
}

const commentForm = z.pick(createCommentRequestSchema, { body: true })
type CommentValues = z.infer<typeof commentForm>

const sentences = sentencesOf({ body: { too_big: (issue) => `No máximo ${issue.maximum} caracteres.` } })

/** The composer of the Post screen: a root comment, or a reply while there is a target. */
export function CommentComposer({ postId, target, onCancel, onSent, inputRef }: Props) {
  const { register, handleSubmit, reset, control, formState } = useForm<CommentValues>({
    resolver: zodResolver(commentForm, { error: sentences }),
    defaultValues: { body: '' },
  })
  const text = useWatch({ control, name: 'body' })
  const comment = useSendComment(postId)
  const { ref: fieldRef, ...field } = register('body')

  function send({ body }: CommentValues) {
    if (!canSend(body) || comment.pending) return
    comment.send(body.trim(), target?.id ?? null, {
      onSuccess: () => {
        reset()
        notify.success('Comentário enviado')
        onSent()
      },
      onError: (error) => notify.error(commentRefusal(error)),
    })
  }

  return (
    <form
      className="sticky bottom-0 z-10 -mx-4 -mb-4 mt-auto flex flex-col gap-2 border-t border-border bg-background px-4 py-3 md:mx-0 md:-mb-6 md:px-0 md:py-4"
      onSubmit={handleSubmit(send)}
    >
      {target && (
        <motion.div
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          transition={ENTER}
          className="flex items-center gap-2"
        >
          <span className="flex-1 truncate text-[13px] font-medium text-muted-foreground">
            Respondendo a @{target.nickname}
          </span>
          <Button onClick={onCancel}>Cancelar</Button>
        </motion.div>
      )}
      {formState.errors.body && (
        <p role="alert" className={fieldErrorClass}>
          {formState.errors.body.message}
        </p>
      )}
      <div className="flex items-center gap-2">
        <label htmlFor="comment-field" className="sr-only">
          Escreva um comentário
        </label>
        <textarea
          id="comment-field"
          {...field}
          ref={(element) => {
            fieldRef(element)
            if (typeof inputRef === 'function') inputRef(element)
            else if (inputRef) inputRef.current = element
          }}
          rows={1}
          placeholder="Escreva um comentário…"
          className={cn(fieldClass, 'h-11 min-w-0 flex-1 resize-none py-2.5 dense:h-10')}
        />
        <Button
          type="submit"
          variant="primary"
          size="icon"
          aria-label="Enviar comentário"
          disabled={!canSend(text) || comment.pending}
          className="dense:size-10"
        >
          <SendIcon />
        </Button>
      </div>
    </form>
  )
}
