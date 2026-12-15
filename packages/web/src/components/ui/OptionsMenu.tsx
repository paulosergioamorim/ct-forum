import { AnimatePresence, motion } from 'motion/react'
import { type KeyboardEvent, type Ref, useState } from 'react'
import { ENTER, LEAVE } from '@/lib/motion'
import { Button } from './button'
import { MoreIcon } from './icons'

export type MenuItem = { label: string; onChoose: () => void }

type Props = {
  /** The accessible name of the button, e.g. "Mais opções do post". */
  label: string
  items: readonly MenuItem[]
  buttonRef?: Ref<HTMLButtonElement>
}

const ITEM =
  'flex min-h-11 w-full cursor-pointer items-center rounded-md px-3 text-left text-sm whitespace-nowrap text-foreground hover:bg-hover dense:min-h-8'

const CLOSED = { opacity: 0, scale: 0.95 }

/** The "Mais opções" button and its menu of items. Escape closes it and gives the focus back. */
export function OptionsMenu({ label, items, buttonRef }: Props) {
  const [open, setOpen] = useState(false)

  function choose(action: () => void) {
    setOpen(false)
    action()
  }

  function onKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (event.key !== 'Escape' || !open) return
    event.stopPropagation()
    setOpen(false)
    event.currentTarget.parentElement?.querySelector('button')?.focus()
  }

  return (
    <div className="relative flex-none">
      <Button
        ref={buttonRef}
        size="icon"
        variant="ghost"
        aria-label={label}
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        onKeyDown={onKeyDown}
      >
        <MoreIcon />
      </Button>
      <AnimatePresence>
        {open && (
          <motion.div
            role="menu"
            aria-label={label}
            onKeyDown={onKeyDown}
            initial={CLOSED}
            animate={{ opacity: 1, scale: 1, transition: ENTER }}
            exit={{ ...CLOSED, transition: LEAVE }}
            className="absolute right-0 z-30 mt-1 flex min-w-40 origin-top-right flex-col rounded-lg border border-border bg-card p-1.5 shadow-2"
          >
            {items.map((item) => (
              <button
                key={item.label}
                type="button"
                role="menuitem"
                className={ITEM}
                onClick={() => choose(item.onChoose)}
              >
                {item.label}
              </button>
            ))}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
