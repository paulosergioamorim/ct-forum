import { type ComponentProps, useId } from 'react'
import { Button } from '@/components/ui/button'
import { fieldClass, fieldErrorClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'

export function FieldError({ message }: { message: string | undefined }) {
  if (!message) return null
  return (
    <p role="alert" className={fieldErrorClass}>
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
      <label htmlFor={id} className="text-sm font-semibold">
        {label}
      </label>
      <input id={id} type="text" className={cn(fieldClass, 'h-11 dense:h-9', className)} {...input} />
      <FieldError message={error} />
    </div>
  )
}

/** "Cancelar" and "Salvar" of a card being edited. */
export function EditActions({ pending, onCancel }: { pending: boolean; onCancel: () => void }) {
  return (
    <div className="flex gap-2">
      <Button onClick={onCancel}>Cancelar</Button>
      <Button type="submit" variant="primary" className="max-md:flex-1" disabled={pending}>
        Salvar
      </Button>
    </div>
  )
}
