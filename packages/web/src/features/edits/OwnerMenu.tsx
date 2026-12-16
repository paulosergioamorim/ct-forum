import { AnimatePresence } from 'motion/react'
import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { OptionsMenu } from '@/components/ui/OptionsMenu'
import { useEdits } from './edits'

type Props = { kind: 'post' | 'comment'; id: string; onEdit: () => void }

/** The "Mais opções" menu of the viewer's own post or comment, with its delete confirmation. */
export function OwnerMenu({ kind, id, onEdit }: Props) {
  const [confirming, setConfirming] = useState(false)
  const opener = useRef<HTMLButtonElement>(null)
  const navigate = useNavigate()
  const edits = useEdits(kind, id)

  function close() {
    setConfirming(false)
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
      <AnimatePresence onExitComplete={() => opener.current?.focus()}>
        {confirming && (
          <ConfirmDialog
            title={kind === 'post' ? 'Apagar este post?' : 'Apagar este comentário?'}
            pending={edits.pending}
            onCancel={close}
            onConfirm={() => {
              edits.remove(() => {
                if (kind === 'post') void navigate('/')
                else setConfirming(false)
              })
            }}
          />
        )}
      </AnimatePresence>
    </>
  )
}
