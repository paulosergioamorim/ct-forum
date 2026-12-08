import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { QueryState } from '@/components/ui/QueryState'
import { CaseCard, useReportQueue } from '@/features/moderation'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'

export function ModerationPage() {
  const queue = useReportQueue('OPEN')

  return (
    <>
      <title>Moderação · Fórum</title>
      <div className="flex flex-1 flex-col gap-4.5">
        <div className="sticky top-0 z-10 -mx-4 -mt-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:border-0 lg:bg-transparent lg:p-0">
          <Link
            to="/profile"
            aria-label="Voltar ao perfil"
            className={cn(buttonVariants({ size: 'icon' }), 'no-underline lg:hidden')}
          >
            <ArrowLeftIcon />
          </Link>
          <h1 className="flex-1 text-[22px] font-semibold tracking-tight">Moderação</h1>
          <div className="lg:hidden">
            <ThemeToggle />
          </div>
        </div>
        <QueryState query={queue}>
          {(data) => (
            <div className="flex flex-col gap-5">
              {data.pages
                .flatMap((page) => page.items)
                .map((report) => (
                  <CaseCard key={report.id} report={report} />
                ))}
            </div>
          )}
        </QueryState>
      </div>
    </>
  )
}
