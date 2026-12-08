import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { OptionsMenu } from '@/components/ui/OptionsMenu'
import { useEdits } from './edits'

type Props = { kind: 'post' | 'comment'; id: string; onEdit: () => void }

/** The "Mais opções" menu of the viewer's own post or comment, with its delete confirmation. */
export function OwnerMenu({ kind, id, onEdit }: Props) {
  const [confirming, setConfirming] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const opener = useRef<HTMLButtonElement>(null)
  const navigate = useNavigate()
  const edits = useEdits(kind, id, setError)

  function close() {
    setConfirming(false)
    setError(null)
    opener.current?.focus()
  }

  return (
    <>
      <OptionsMenu
        buttonRef={opener}
        label={kind === 'post' ? 'Mais opções do post' : 'Mais opções do comentário'}
        items={[
          { label: 'Editar', onChoose: onEdit },
          { label: 'Apagar', onChoose: () => setConfirming(true) },
        ]}
      />
      {confirming && (
        <ConfirmDialog
          title={kind === 'post' ? 'Apagar este post?' : 'Apagar este comentário?'}
          error={error}
          pending={edits.pending}
          onCancel={close}
          onConfirm={() => {
            setError(null)
            edits.remove(() => {
              if (kind === 'post') void navigate('/')
              else setConfirming(false)
            })
          }}
        />
      )}
    </>
  )
}
