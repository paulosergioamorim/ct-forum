import { motion } from 'motion/react'
import type { ReactNode } from 'react'
import { cn } from '@/lib/cn'
import { ENTER, LEAVE } from '@/lib/motion'
import { carryToastsInto } from '@/lib/notify'

type Props = {
  label: string
  /** Escape ends here too. */
  onClose: () => void
  className?: string
  children: ReactNode
}

const FADED = { opacity: 0, '--backdrop-opacity': 0 }
const PRESENT = { opacity: 1, scale: 1, y: 0, '--backdrop-opacity': 1 }

/**
 * A modal dialog, mounted only while it is open. Inside an `AnimatePresence` it also animates out: the page stays inert
 * until it is gone, so the focus goes back to the opener in `onExitComplete`, not in `onClose`.
 */
export function Modal({ label, onClose, className, children }: Props) {
  return (
    <motion.dialog
      ref={(element) => {
        if (!element) return
        if (!element.open) element.showModal()
        return carryToastsInto(element)
      }}
      aria-modal="true"
      aria-label={label}
      onCancel={(event) => {
        // the browser would close it at once, with no time to animate
        event.preventDefault()
        onClose()
      }}
      onClose={onClose}
      initial={{ ...FADED, scale: 0.97, y: 12 }}
      animate={{ ...PRESENT, transition: ENTER }}
      // only fades: with reduced motion a change of size or place would show as a jump
      exit={{ ...FADED, transition: LEAVE }}
      className={cn(
        'max-h-[90dvh] overflow-y-auto border border-border bg-card p-0 text-foreground shadow-2',
        className,
      )}
    >
      {children}
    </motion.dialog>
  )
}
