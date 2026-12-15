import { motion } from 'motion/react'
import type { ReactNode } from 'react'
import { ENTER, enterDelay, LEAVE } from '@/lib/motion'

type Props = {
  /** The place of the item in the page it came with, so the items of a page follow each other in. */
  index?: number
  className?: string
  children: ReactNode
}

/** An item of a list: it rises into place, and fades out when an `AnimatePresence` around the list lets it go. */
export function EnterItem({ index = 0, className, children }: Props) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0, transition: { ...ENTER, delay: enterDelay(index) } }}
      exit={{ opacity: 0, transition: LEAVE }}
      className={className}
    >
      {children}
    </motion.div>
  )
}
