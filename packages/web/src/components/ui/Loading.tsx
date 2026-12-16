import type { ReactNode } from 'react'
import { cn } from '@/lib/cn'

/**
 * "Carregando…" that stays invisible for the first 200 ms (CSS `loading-delay`), so a wait that ends at once, such as a
 * lazy page or a cached answer, never flashes the text. It is in the DOM from the first frame, for screen readers.
 */
export function Loading({
  children = 'Carregando…',
  className,
}: {
  children?: ReactNode
  className?: string
}) {
  return (
    <p role="status" className={cn('loading-delay text-sm text-muted-foreground', className)}>
      {children}
    </p>
  )
}
