import { useState } from 'react'
import { Link } from 'react-router'
import { Button, buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { pageBarClass, pageTitleClass } from '@/components/ui/styles'
import {
  CaseCard,
  emptyText,
  nextPageErrorMessage,
  type QueueStatus,
  queueErrorMessage,
  useReportQueue,
} from '@/features/moderation'
import { ThemeToggle } from '@/features/theme'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'

const TABS: { status: QueueStatus; label: string }[] = [
  { status: 'OPEN', label: 'Abertas' },
  { status: 'RESOLVED', label: 'Resolvidas' },
]

export function ModerationPage() {
  const [status, setStatus] = useState<QueueStatus>('OPEN')

  return (
    <>
      <title>Moderação · Fórum</title>
      <div className="flex flex-1 flex-col gap-4.5">
        <div className={pageBarClass}>
          <Link
            to="/profile"
            aria-label="Voltar ao perfil"
            className={cn(buttonVariants({ size: 'icon' }), 'no-underline md:hidden')}
          >
            <ArrowLeftIcon />
          </Link>
          <h1 className={pageTitleClass}>Moderação</h1>
          <div className="md:hidden">
            <ThemeToggle />
          </div>
        </div>
        <div className="flex border border-border bg-card shadow-1">
          {TABS.map((tab) => (
            <button
              key={tab.status}
              type="button"
              aria-pressed={tab.status === status}
              onClick={() => setStatus(tab.status)}
              className={cn(
                'h-11 flex-1 cursor-pointer border-0 text-[13px] font-semibold',
                tab.status === status ? 'bg-foreground text-background' : 'bg-transparent text-foreground',
              )}
            >
              {tab.label}
            </button>
          ))}
        </div>
        <Queue key={status} status={status} />
        <p className="font-mono text-xs leading-snug text-muted-foreground">
          Ordem: mais denunciados primeiro nas abertas; resolvidos mais recentes primeiro.
        </p>
      </div>
    </>
  )
}

function Queue({ status }: { status: QueueStatus }) {
  const queue = useReportQueue(status)
  const { hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = queue
  const loadMore = () => {
    if (hasNextPage && !isFetchingNextPage && !isFetchNextPageError) void fetchNextPage()
  }
  const endRef = useNearEnd(loadMore)
  const [actingId, setActingId] = useState<string | null>(null)
  // a failed later page leaves the cases on screen; only a failed first page replaces them with the error
  const firstPage = {
    data: queue.data,
    error: isFetchNextPageError ? null : queue.error,
    isPending: queue.isPending,
    refetch: queue.refetch,
  }

  return (
    <QueryState query={firstPage} errorMessage={queueErrorMessage}>
      {(data) => {
        const reports = data.pages.flatMap((page) => page.items)
        if (reports.length === 0) return <EmptyQueue status={status} />
        return (
          <div className="flex flex-col gap-5">
            {reports.map((report) => (
              <CaseCard
                key={report.id}
                report={report}
                acting={actingId === report.id}
                onStartActing={() => setActingId(report.id)}
                onStopActing={() => setActingId(null)}
              />
            ))}
            {isFetchNextPageError && (
              <div role="alert" className="flex flex-col gap-3 border border-border bg-card p-4 shadow-2">
                <p>{nextPageErrorMessage(queue.error)}</p>
                <Button className="self-start" onClick={() => void fetchNextPage()}>
                  Tentar novamente
                </Button>
              </div>
            )}
            {isFetchingNextPage && <Loading />}
            {hasNextPage && <div ref={endRef} aria-hidden="true" className="h-px" />}
          </div>
        )
      }}
    </QueryState>
  )
}

function EmptyQueue({ status }: { status: QueueStatus }) {
  const { title, sentence } = emptyText(status)
  return (
    <div
      role="status"
      className="flex flex-col gap-2 border border-dashed border-foreground bg-card px-4 py-9 text-center"
    >
      <div className="text-[22px] font-semibold tracking-tight">{title}</div>
      <p className="font-mono text-[13px] text-muted-foreground">{sentence}</p>
    </div>
  )
}
