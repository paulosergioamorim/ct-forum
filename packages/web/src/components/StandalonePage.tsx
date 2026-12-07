import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { ThemeToggle } from './ThemeToggle'

/** A page without the navigation: the header of the prototype's 404/403 screens (logo to the feed, theme). */
export function StandalonePage({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="flex items-center gap-2.5 border-b border-border bg-card px-4 pt-3.5 pb-3">
        <Link to="/" aria-label="Ir para o feed" className="flex flex-1 items-center gap-2.5">
          <span className="flex size-11 items-center justify-center border border-border bg-primary text-lg font-semibold tracking-tight text-primary-foreground shadow-1">
            CT
          </span>
          <span className="text-[26px] font-semibold tracking-tight">Fórum</span>
        </Link>
        <ThemeToggle />
      </header>
      <main className="w-full max-w-[72ch] flex-1 p-4 lg:p-6">{children}</main>
    </div>
  )
}
