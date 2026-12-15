import { motion } from 'motion/react'
import { useId } from 'react'
import { cn } from '@/lib/cn'
import { SLIDE } from '@/lib/motion'

type Option<T> = { value: T; label: string }

type Props<T> = {
  /** What is being chosen, for screen readers: "Ordem", "Categorias". */
  legend: string
  options: readonly Option<T>[]
  chosen: T
  onChoose: (value: T) => void
  className?: string
}

const ITEM =
  'relative isolate flex min-h-11 flex-none cursor-pointer items-center text-sm whitespace-nowrap dense:min-h-9'

/** Tabs over a line; the mark under the chosen one slides to the next. */
export function Tabs<T extends string>({ legend, options, chosen, onChoose, className }: Props<T>) {
  const mark = useId()
  return (
    <fieldset className={cn('flex min-w-0 gap-1', className)}>
      <legend className="sr-only">{legend}</legend>
      {options.map(({ value, label }) => {
        const on = value === chosen
        return (
          <button
            key={value}
            type="button"
            aria-pressed={on}
            onClick={() => onChoose(value)}
            className={cn(
              ITEM,
              'rounded-md px-3 hover:bg-hover',
              on ? 'font-semibold text-foreground' : 'text-muted-foreground',
            )}
          >
            {label}
            {on && (
              <motion.span
                layoutId={mark}
                transition={SLIDE}
                className="absolute inset-x-2 -bottom-px h-0.5 rounded-full bg-accent"
              />
            )}
          </button>
        )
      })}
    </fieldset>
  )
}

/** A row of filters that scrolls sideways; the tint of the chosen one slides to the next. */
export function FilterRow<T extends string | null>({
  legend,
  options,
  chosen,
  onChoose,
  className,
}: Props<T>) {
  const mark = useId()
  return (
    <fieldset
      className={cn(
        '-mx-4 flex min-w-0 gap-1 overflow-x-auto px-4 py-1 md:mx-0 md:flex-wrap md:px-0',
        className,
      )}
    >
      <legend className="sr-only">{legend}</legend>
      {options.map(({ value, label }) => {
        const on = value === chosen
        return (
          <button
            key={value ?? ''}
            type="button"
            aria-pressed={on}
            onClick={() => onChoose(value)}
            className={cn(
              ITEM,
              'rounded-full px-3.5 dense:min-h-8 dense:px-3',
              on ? 'font-medium text-accent' : 'text-muted-foreground hover:bg-hover hover:text-foreground',
            )}
          >
            {on && (
              <motion.span
                layoutId={mark}
                transition={SLIDE}
                className="absolute inset-0 -z-10 rounded-full bg-accent-muted"
              />
            )}
            {label}
          </button>
        )
      })}
    </fieldset>
  )
}
