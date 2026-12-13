import { type ComponentProps, useId } from 'react'
import { cn } from '@/lib/cn'

export const inputClass =
  'border-2 border-foreground bg-background px-3 text-base font-semibold text-foreground'
export const cardClass = 'border border-border bg-card shadow-2'

export function FieldError({ message }: { message: string | undefined }) {
  if (!message) return null
  return (
    <p
      role="alert"
      className="border border-border bg-forbidden px-2.5 py-1.5 font-mono text-[13px] font-bold text-cat-foreground"
    >
      {message}
    </p>
  )
}

type Props = ComponentProps<'input'> & { label: string; error: string | undefined }

/** A labelled input with the sentence of its refusal under it. */
export function TextField({ label, error, className, ...input }: Props) {
  const id = useId()
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-[13px] font-semibold">
        {label}
      </label>
      <input id={id} type="text" className={cn(inputClass, 'h-12', className)} {...input} />
      <FieldError message={error} />
    </div>
  )
}
