import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { ThemeToggle } from '@/features/theme'
import { Brand } from './Brand'

/** A page without the navigation: the 404 and 403 screens and the deleted account (logo to the feed, theme). */
export function StandalonePage({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="flex h-15 items-center gap-2 border-b border-border bg-muted px-4">
        <div className="flex flex-1">
          <Link to="/" className="rounded-md no-underline">
            <Brand />
          </Link>
        </div>
        <ThemeToggle />
      </header>
      <main className="mx-auto w-full max-w-[36rem] flex-1 p-4 md:py-12">{children}</main>
    </div>
  )
}
