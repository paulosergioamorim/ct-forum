import { useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { CloseIcon, FlagIcon } from '@/components/ui/icons'
import { cn } from '@/lib/cn'
import {
  clampDetails,
  DETAILS_MAX,
  REASONS,
  type ReportReason,
  reportErrorMessage,
  validate,
} from '@/lib/reportForm'
import { useReportComment } from '../api/generated/hooks/useReportComment'
import { useReportPost } from '../api/generated/hooks/useReportPost'

export type ReportTarget = { kind: 'post' | 'comment'; id: string; quote: string }

type Failure = { text: string; tone: 'reason' | 'refused' }

/** The report sheet: a modal dialog opened by `ReportButton`, mounted only while it is open. */
export function ReportSheet({ target, onClose }: { target: ReportTarget; onClose: () => void }) {
  const [reason, setReason] = useState<ReportReason | null>(null)
  const [details, setDetails] = useState('')
  const [failure, setFailure] = useState<Failure | null>(null)
  const [done, setDone] = useState(false)
  const reportPost = useReportPost()
  const reportComment = useReportComment()
  const pending = reportPost.isPending || reportComment.isPending

  function send() {
    const message = validate({ reason })
    if (message || !reason) {
      setFailure({ text: message ?? '', tone: 'reason' })
      return
    }
    const callbacks = {
      onSuccess: () => setDone(true),
      onError: (error: unknown) => setFailure({ text: reportErrorMessage(error), tone: 'refused' }),
    }
    setFailure(null)
    const body = { reason, details }
    if (target.kind === 'post') reportPost.mutate({ path: { id: target.id }, body }, callbacks)
    else reportComment.mutate({ path: { id: target.id }, body }, callbacks)
  }

  return (
    <dialog
      ref={(element) => {
        if (element && !element.open) element.showModal()
      }}
      aria-modal="true"
      aria-label="Denunciar"
      onClose={onClose}
      className="m-0 mt-auto max-h-[90dvh] w-full max-w-none overflow-y-auto border-t border-border bg-card p-0 text-foreground shadow-2 backdrop:bg-foreground/60 sm:m-auto sm:max-w-lg sm:border"
    >
      {done ? (
        <div role="status" className="flex flex-col gap-3.5 px-4.5 py-5.5">
          <div className="self-start border border-border bg-cat-5 px-2.5 py-1.5 font-mono text-[13px] font-bold text-cat-foreground">
            Denúncia enviada
          </div>
          <p className="text-base leading-snug font-medium">
            A moderação vai analisar. Obrigado por ajudar a manter o fórum em ordem.
          </p>
          <Button variant="primary" className="h-13" onClick={onClose}>
            Fechar
          </Button>
        </div>
      ) : (
        <div className="flex flex-col gap-3.5 p-4.5">
          <div className="flex items-center gap-2.5">
            <h2 className="flex-1 text-[22px] font-semibold tracking-tight">
              {target.kind === 'post' ? 'Denunciar post' : 'Denunciar comentário'}
            </h2>
            <Button size="icon" aria-label="Fechar" onClick={onClose}>
              <CloseIcon />
            </Button>
          </div>
          <p className="line-clamp-3 border-l-[3px] border-border px-3 py-2 text-sm leading-snug text-muted-foreground">
            {target.quote}
          </p>
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-2 text-[13px] font-semibold">Motivo</legend>
            {REASONS.map((option) => {
              const on = reason === option.value
              return (
                <button
                  key={option.value}
                  type="button"
                  aria-pressed={on}
                  onClick={() => {
                    setReason(option.value)
                    setFailure(null)
                  }}
                  className={cn(
                    'flex min-h-13 cursor-pointer items-center gap-3 border-2 border-foreground px-3 py-1.5 text-left',
                    on ? 'bg-primary text-primary-foreground' : 'bg-card text-foreground shadow-1',
                  )}
                >
                  <span
                    aria-hidden="true"
                    className={cn(
                      'size-5 flex-none border-2 border-current',
                      on ? 'bg-primary-foreground' : 'bg-transparent',
                    )}
                  />
                  <span className="flex flex-col leading-tight">
                    <span className="text-base font-semibold">{option.label}</span>
                    <span className="font-mono text-xs">{option.hint}</span>
                  </span>
                </button>
              )
            })}
          </fieldset>
          <div className="flex flex-col gap-1.5">
            <div className="flex items-baseline justify-between">
              <label htmlFor="report-details" className="text-[13px] font-semibold">
                Detalhes <span className="font-normal">(opcional)</span>
              </label>
              <span className="font-mono text-xs text-muted-foreground">
                {details.length}/{DETAILS_MAX}
              </span>
            </div>
            <textarea
              id="report-details"
              rows={2}
              maxLength={DETAILS_MAX}
              value={details}
              onChange={(event) => setDetails(clampDetails(event.target.value))}
              placeholder="Conte o que aconteceu"
              className="resize-none border-2 border-foreground bg-background px-3 py-2.5 text-[15px] font-medium text-foreground"
            />
          </div>
          {failure && (
            <p
              role="alert"
              className={cn(
                'border border-border px-3 py-2 font-mono text-[13px] font-bold text-highlight-foreground',
                failure.tone === 'reason' ? 'bg-forbidden' : 'bg-highlight',
              )}
            >
              {failure.text}
            </p>
          )}
          <div className="flex gap-2.5">
            <Button className="h-13 px-4" onClick={onClose}>
              Cancelar
            </Button>
            <Button variant="primary" className="h-13 flex-1 text-[15px]" disabled={pending} onClick={send}>
              Enviar denúncia
            </Button>
          </div>
        </div>
      )}
    </dialog>
  )
}

/** The flag of a comment or the "Denunciar" of a post: opens the sheet and gets the focus back. */
export function ReportButton({
  target,
  ariaLabel,
  label,
  className,
}: {
  target: ReportTarget
  ariaLabel: string
  label?: string
  className?: string
}) {
  const [open, setOpen] = useState(false)
  const opener = useRef<HTMLButtonElement>(null)

  function close() {
    setOpen(false)
    opener.current?.focus()
  }

  return (
    <>
      <Button
        ref={opener}
        size={label ? 'default' : 'icon'}
        aria-label={ariaLabel}
        className={cn('text-[13px]', className)}
        onClick={() => setOpen(true)}
      >
        <FlagIcon />
        {label}
      </Button>
      {open && <ReportSheet target={target} onClose={close} />}
    </>
  )
}
