import { AnimatePresence } from 'motion/react'
import { useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { OptionsMenu } from '@/components/ui/OptionsMenu'
import { ReasonField } from './ReasonField'
import { type ReasonValues, reasonResolver } from './reasonRules'
import { useRemoveContent } from './removeContent'

type Props = { kind: 'post' | 'comment'; id: string }

/** The "Mais opções" menu of someone else's post or comment for a moderator, with the dialog that asks the reason. */
export function ModeratorMenu({ kind, id }: Props) {
  const [removing, setRemoving] = useState(false)
  const { register, handleSubmit, reset, formState } = useForm<ReasonValues>({
    resolver: reasonResolver,
    defaultValues: { reason: '' },
  })
  const opener = useRef<HTMLButtonElement>(null)
  const removal = useRemoveContent(kind, id)

  function close() {
    setRemoving(false)
    reset()
  }

  const confirm = handleSubmit(({ reason }) => removal.remove(reason, close))

  return (
    <>
      <OptionsMenu
        buttonRef={opener}
        label={kind === 'post' ? 'Mais opções do post' : 'Mais opções do comentário'}
        items={[{ label: 'Remover (moderação)', onChoose: () => setRemoving(true) }]}
      />
      <AnimatePresence onExitComplete={() => opener.current?.focus()}>
        {removing && (
          <ConfirmDialog
            title={kind === 'post' ? 'Remover este post?' : 'Remover este comentário?'}
            pending={removal.pending}
            confirmLabel="Remover"
            onCancel={close}
            onConfirm={confirm}
          >
            <ReasonField field={register('reason')} message={formState.errors.reason?.message} />
          </ConfirmDialog>
        )}
      </AnimatePresence>
    </>
  )
}
