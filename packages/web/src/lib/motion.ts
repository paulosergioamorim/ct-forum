/** How the app moves, in one place: short, easing out, never bouncing. */

const EASE_OUT = [0.16, 1, 0.3, 1] as const

export const FADE = { duration: 0.18, ease: 'easeOut' } as const
export const ENTER = { duration: 0.28, ease: EASE_OUT } as const
export const LEAVE = { duration: 0.12, ease: 'easeIn' } as const
/** A mark that slides from one choice to another. */
export const SLIDE = { type: 'spring', bounce: 0, visualDuration: 0.24 } as const

const STEP_SECONDS = 0.03
const STAGGERED_ITEMS = 8

/** The wait of an item before it enters its list: the first ones follow each other, the rest come with the last. */
export function enterDelay(index: number): number {
  return Math.min(index, STAGGERED_ITEMS - 1) * STEP_SECONDS
}
