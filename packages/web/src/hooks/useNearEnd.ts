import { useCallback } from 'react'

/**
 * A ref for the element after the last card: `onNear` runs when it comes within one screen of the scroll container
 * (the nearest `[data-scroll-root]`, else the viewport). No effect: the observer lives in the ref callback, which React
 * cleans up when the element goes or the callback changes. `onNear` must be a no-op while a request is in flight.
 */
export function useNearEnd(onNear: () => void) {
  return useCallback(
    (element: HTMLElement | null) => {
      if (!element) return
      const root = element.closest<HTMLElement>('[data-scroll-root]')
      const observer = new IntersectionObserver(
        (entries) => {
          if (entries.some((entry) => entry.isIntersecting)) onNear()
        },
        { root, rootMargin: '0px 0px 100% 0px' },
      )
      observer.observe(element)
      return () => observer.disconnect()
    },
    [onNear],
  )
}
