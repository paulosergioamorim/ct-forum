import { useRef, useState } from 'react'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { OptionsMenu } from '@/components/ui/OptionsMenu'
import { ReasonField } from './ReasonField'
import { validReason } from './reasonRules'
import { useRemoveContent } from './removeContent'

type Props = { kind: 'post' | 'comment'; id: string }

/** The "Mais opções" menu of someone else's post or comment for a moderator, with the dialog that asks the reason. */
export function ModeratorMenu({ kind, id }: Props) {
  const [removing, setRemoving] = useState(false)
  const [reason, setReason] = useState('')
  const [invalid, setInvalid] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const opener = useRef<HTMLButtonElement>(null)
  const removal = useRemoveContent(kind, id, setError)

  function close() {
    setRemoving(false)
    setReason('')
    setInvalid(false)
    setError(null)
    opener.current?.focus()
  }

  function confirm() {
    const valid = validReason(reason)
    setInvalid(valid === null)
    if (valid === null) return
    setError(null)
    removal.remove(valid, close)
  }

  return (
    <>
      <OptionsMenu
        buttonRef={opener}
        label={kind === 'post' ? 'Mais opções do post' : 'Mais opções do comentário'}
        items={[{ label: 'Remover (moderação)', onChoose: () => setRemoving(true) }]}
      />
      {removing && (
        <ConfirmDialog
          title={kind === 'post' ? 'Remover este post?' : 'Remover este comentário?'}
          error={error}
          pending={removal.pending}
          confirmLabel="Remover"
          onCancel={close}
          onConfirm={confirm}
        >
          <ReasonField
            value={reason}
            onChange={(value) => {
              setReason(value)
              setInvalid(false)
            }}
            invalid={invalid}
          />
        </ConfirmDialog>
      )}
    </>
  )
}
