import { AnimatePresence } from 'motion/react'
import { useRef, useState } from 'react'
import { type Control, useForm, useWatch } from 'react-hook-form'
import { useReportComment } from '@/api/generated/hooks/useReportComment'
import { useReportPost } from '@/api/generated/hooks/useReportPost'
import { Button } from '@/components/ui/button'
import { CloseIcon, FlagIcon } from '@/components/ui/icons'
import { Modal } from '@/components/ui/Modal'
import { fieldClass, fieldErrorClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'
import { DETAILS_MAX, REASONS, type ReportValues, reportErrorMessage, reportResolver } from './reportForm'

export type ReportTarget = { kind: 'post' | 'comment'; id: string; quote: string }

/** "n/max" of the details: the only part of the sheet that follows each keystroke. */
function DetailsCounter({ control }: { control: Control<ReportValues> }) {
  const details = useWatch({ control, name: 'details' })
  return (
    <span className="text-xs text-muted-foreground tabular-nums">
      {(details ?? '').length}/{DETAILS_MAX}
    </span>
  )
}

/** The report sheet: a modal dialog opened by `ReportButton`, mounted only while it is open. */
export function ReportSheet({ target, onClose }: { target: ReportTarget; onClose: () => void }) {
  const { register, handleSubmit, setValue, control, formState } = useForm<ReportValues>({
    resolver: reportResolver,
    defaultValues: { details: '' },
  })
  const reason = useWatch({ control, name: 'reason' })
  const reportPost = useReportPost()
  const reportComment = useReportComment()
  const pending = reportPost.isPending || reportComment.isPending
  const fieldError = formState.errors.reason?.message ?? formState.errors.details?.message

  function send(body: ReportValues) {
    if (pending) return
    const callbacks = {
      onSuccess: () => {
        notify.success('Denúncia enviada')
        onClose()
      },
      onError: (error: unknown) => notify.error(reportErrorMessage(error)),
    }
    if (target.kind === 'post') reportPost.mutate({ path: { id: target.id }, body }, callbacks)
    else reportComment.mutate({ path: { id: target.id }, body }, callbacks)
  }

  return (
    <Modal
      label="Denunciar"
      onClose={onClose}
      className="m-0 mt-auto w-full max-w-none rounded-t-lg sm:m-auto sm:max-w-lg sm:rounded-lg"
    >
      <form noValidate onSubmit={handleSubmit(send)} className="flex flex-col gap-4 p-4">
        <div className="flex items-center gap-2">
          <h2 className="flex-1 text-base font-semibold">
            {target.kind === 'post' ? 'Denunciar post' : 'Denunciar comentário'}
          </h2>
          <Button size="icon" variant="ghost" aria-label="Fechar" onClick={onClose}>
            <CloseIcon />
          </Button>
        </div>
        <p className="line-clamp-3 rounded-md bg-muted px-3 py-2 text-sm text-muted-foreground">
          {target.quote}
        </p>
        <fieldset className="flex flex-col">
          <legend className="mb-2 text-sm font-semibold">Motivo</legend>
          <div className="divide-y divide-border rounded-md border border-border">
            {REASONS.map((option) => {
              const on = reason === option.value
              return (
                <button
                  key={option.value}
                  type="button"
                  aria-pressed={on}
                  onClick={() => setValue('reason', option.value, { shouldValidate: formState.isSubmitted })}
                  className={cn(
                    'flex min-h-13 w-full cursor-pointer items-center gap-3 px-3 py-2 text-left first:rounded-t-[5px] last:rounded-b-[5px]',
                    on ? 'bg-accent-muted' : 'hover:bg-muted',
                  )}
                >
                  <span
                    aria-hidden="true"
                    className={cn(
                      'size-4 flex-none rounded-full',
                      on ? 'border-5 border-accent' : 'border border-input',
                    )}
                  />
                  <span className="flex flex-col">
                    <span className="text-sm font-medium">{option.label}</span>
                    <span className="text-[13px] text-muted-foreground">{option.hint}</span>
                  </span>
                </button>
              )
            })}
          </div>
        </fieldset>
        <div className="flex flex-col gap-2">
          <div className="flex items-baseline justify-between">
            <label htmlFor="report-details" className="text-sm font-semibold">
              Detalhes <span className="font-normal">(opcional)</span>
            </label>
            <DetailsCounter control={control} />
          </div>
          <textarea
            id="report-details"
            rows={2}
            maxLength={DETAILS_MAX}
            {...register('details')}
            placeholder="Conte o que aconteceu"
            className={cn(fieldClass, 'resize-none py-2')}
          />
        </div>
        {fieldError && (
          <p role="alert" className={fieldErrorClass}>
            {fieldError}
          </p>
        )}
        <div className="flex gap-2 dense:justify-end">
          <Button onClick={onClose}>Cancelar</Button>
          <Button type="submit" variant="primary" className="max-md:flex-1" disabled={pending}>
            Enviar denúncia
          </Button>
        </div>
      </form>
    </Modal>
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

  return (
    <>
      <Button
        ref={opener}
        variant="ghost"
        size={label ? 'default' : 'icon'}
        aria-label={ariaLabel}
        className={className}
        onClick={() => setOpen(true)}
      >
        <FlagIcon />
        {label}
      </Button>
      <AnimatePresence onExitComplete={() => opener.current?.focus()}>
        {open && <ReportSheet target={target} onClose={() => setOpen(false)} />}
      </AnimatePresence>
    </>
  )
}
