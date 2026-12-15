import type { ReactNode } from 'react'
import { Button } from './button'
import { Modal } from './Modal'

type Props = {
  title: string
  /** Shown under the title, for a dialog that asks for more than a yes. */
  children?: ReactNode
  pending?: boolean
  /** Defaults: "Cancelar" and "Apagar". */
  cancelLabel?: string
  confirmLabel?: string
  onConfirm: () => void
  /** "Cancelar" and Escape both end here. */
  onCancel: () => void
}

/** A modal confirmation of something that cannot be undone, mounted only while it is open. */
export function ConfirmDialog({
  title,
  children,
  pending,
  cancelLabel = 'Cancelar',
  confirmLabel = 'Apagar',
  onConfirm,
  onCancel,
}: Props) {
  return (
    <Modal label={title} onClose={onCancel} className="m-auto w-[calc(100%-2rem)] max-w-md rounded-lg">
      <div className="flex flex-col gap-4 p-4">
        <h2 className="text-base font-semibold">{title}</h2>
        {children}
        <div className="flex gap-2 dense:justify-end">
          <Button className="max-md:flex-1" onClick={onCancel}>
            {cancelLabel}
          </Button>
          <Button variant="danger" className="max-md:flex-1" disabled={pending} onClick={onConfirm}>
            {confirmLabel}
          </Button>
        </div>
      </div>
    </Modal>
  )
}
