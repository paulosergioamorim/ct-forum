import { useId } from 'react'
import type { UseFormRegisterReturn } from 'react-hook-form'
import { REASON_PLACEHOLDER } from './reasonRules'

type Props = { field: UseFormRegisterReturn<'reason'>; message?: string }

/** "Motivo da remoção": the field both removals ask, with the sentence for a reason that cannot be sent. */
export function ReasonField({ field, message }: Props) {
  const id = useId()
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-[13px] font-semibold">
        Motivo da remoção
      </label>
      <textarea
        id={id}
        rows={2}
        {...field}
        placeholder={REASON_PLACEHOLDER}
        className="resize-none border-2 border-foreground bg-card px-3 py-2.5 text-[15px] font-medium text-foreground placeholder:text-muted-foreground"
      />
      {message && (
        <p
          role="alert"
          className="border border-border bg-cat-4 px-2.5 py-1.5 font-mono text-[13px] font-bold text-cat-foreground"
        >
          {message}
        </p>
      )}
    </div>
  )
}
