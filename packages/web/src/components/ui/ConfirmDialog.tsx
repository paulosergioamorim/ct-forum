import type { ReactNode } from 'react'
import { Button } from './button'

type Props = {
  title: string
  /** Shown under the title, for a dialog that asks for more than a yes. */
  children?: ReactNode
  error?: string | null
  pending?: boolean
  /** Defaults: "Cancelar" and "Apagar". */
  cancelLabel?: string
  confirmLabel?: string
  onConfirm: () => void
  /** "Cancelar" and Escape (the dialog's `close` event) both end here. */
  onCancel: () => void
}

/** A modal confirmation, mounted only while it is open (as `ReportSheet`). */
export function ConfirmDialog({
  title,
  children,
  error,
  pending,
  cancelLabel = 'Cancelar',
  confirmLabel = 'Apagar',
  onConfirm,
  onCancel,
}: Props) {
  return (
    <dialog
      ref={(element) => {
        if (element && !element.open) element.showModal()
      }}
      aria-modal="true"
      aria-label={title}
      onClose={onCancel}
      className="m-auto w-[calc(100%-2rem)] max-w-sm border-2 border-foreground bg-card p-0 text-foreground shadow-2 backdrop:bg-foreground/60"
    >
      <div className="flex flex-col gap-3.5 p-4.5">
        <h2 className="text-[22px] font-semibold tracking-tight">{title}</h2>
        {children}
        {error && (
          <p
            role="alert"
            className="border border-border bg-highlight px-3 py-2 font-mono text-[13px] font-bold text-highlight-foreground"
          >
            {error}
          </p>
        )}
        <div className="flex gap-2.5">
          <Button className="h-13 flex-1 px-4" onClick={onCancel}>
            {cancelLabel}
          </Button>
          <Button variant="primary" className="h-13 flex-1 px-4" disabled={pending} onClick={onConfirm}>
            {confirmLabel}
          </Button>
        </div>
      </div>
    </dialog>
  )
}
