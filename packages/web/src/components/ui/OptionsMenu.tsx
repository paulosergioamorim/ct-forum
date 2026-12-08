import { type KeyboardEvent, type Ref, useState } from 'react'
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
  'flex min-h-11 w-full cursor-pointer items-center border-0 bg-card px-4 text-left text-sm font-semibold text-foreground hover:bg-muted'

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
        aria-label={label}
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        onKeyDown={onKeyDown}
      >
        <MoreIcon />
      </Button>
      {open && (
        <div
          role="menu"
          aria-label={label}
          onKeyDown={onKeyDown}
          className="absolute right-0 z-10 mt-1 flex min-w-36 flex-col border-2 border-foreground bg-card shadow-2"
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
        </div>
      )}
    </div>
  )
}
