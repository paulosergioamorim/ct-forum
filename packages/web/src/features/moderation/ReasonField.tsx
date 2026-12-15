import { useId } from 'react'
import type { UseFormRegisterReturn } from 'react-hook-form'
import { fieldClass, fieldErrorClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { REASON_PLACEHOLDER } from './reasonRules'

type Props = { field: UseFormRegisterReturn<'reason'>; message?: string }

/** "Motivo da remoção": the field both removals ask, with the sentence for a reason that cannot be sent. */
export function ReasonField({ field, message }: Props) {
  const id = useId()
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-sm font-semibold">
        Motivo da remoção
      </label>
      <textarea
        id={id}
        rows={2}
        {...field}
        placeholder={REASON_PLACEHOLDER}
        className={cn(fieldClass, 'resize-none py-2')}
      />
      {message && (
        <p role="alert" className={fieldErrorClass}>
          {message}
        </p>
      )}
    </div>
  )
}
