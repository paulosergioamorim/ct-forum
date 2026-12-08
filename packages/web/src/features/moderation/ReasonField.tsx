import { useId } from 'react'
import { REASON_ERROR } from './reasonRules'

type Props = { value: string; onChange: (value: string) => void; invalid: boolean }

/** "Motivo da remoção": the field both removals ask, with the sentence for a reason that cannot be sent. */
export function ReasonField({ value, onChange, invalid }: Props) {
  const id = useId()
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-[13px] font-semibold">
        Motivo da remoção
      </label>
      <textarea
        id={id}
        rows={2}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        placeholder="3 a 300 caracteres. Fica no registro da moderação."
        className="resize-none border-2 border-foreground bg-card px-3 py-2.5 text-[15px] font-medium text-foreground placeholder:text-muted-foreground"
      />
      {invalid && (
        <p
          role="alert"
          className="border border-border bg-cat-4 px-2.5 py-1.5 font-mono text-[13px] font-bold text-cat-foreground"
        >
          {REASON_ERROR}
        </p>
      )}
    </div>
  )
}
