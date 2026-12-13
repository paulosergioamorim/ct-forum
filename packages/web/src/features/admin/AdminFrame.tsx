import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'

type Props = { title: string; backTo?: string; children: ReactNode }

/** The top bar of every page of the admin area; on a phone it replaces the header of the shell. */
export function AdminFrame({ title, backTo, children }: Props) {
  return (
    <>
      <title>{`${title} · Fórum`}</title>
      <div className="flex flex-1 flex-col gap-4.5">
        <div className="sticky top-0 z-10 -mx-4 -mt-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:border-0 lg:bg-transparent lg:p-0">
          {backTo && (
            <Link
              to={backTo}
              aria-label="Voltar"
              className={cn(buttonVariants({ size: 'icon' }), 'no-underline lg:hidden')}
            >
              <ArrowLeftIcon />
            </Link>
          )}
          <h1 className="flex-1 text-[22px] font-semibold tracking-tight">{title}</h1>
          <div className="lg:hidden">
            <ThemeToggle />
          </div>
        </div>
        {children}
      </div>
    </>
  )
}
