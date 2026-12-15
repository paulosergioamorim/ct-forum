import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { pageBarClass, pageTitleClass } from '@/components/ui/styles'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'

type Props = { title: string; backTo?: string; children: ReactNode }

/** The top bar of every page of the admin area; on a phone it replaces the header of the shell. */
export function AdminFrame({ title, backTo, children }: Props) {
  return (
    <>
      <title>{`${title} · Fórum`}</title>
      <div className="flex flex-1 flex-col gap-4.5">
        <div className={pageBarClass}>
          {backTo && (
            <Link
              to={backTo}
              aria-label="Voltar"
              className={cn(buttonVariants({ size: 'icon' }), 'no-underline md:hidden')}
            >
              <ArrowLeftIcon />
            </Link>
          )}
          <h1 className={pageTitleClass}>{title}</h1>
          <div className="md:hidden">
            <ThemeToggle />
          </div>
        </div>
        {children}
      </div>
    </>
  )
}
