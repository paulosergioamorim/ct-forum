import { AnimatePresence, motion } from 'motion/react'
import { useState } from 'react'
import { Link } from 'react-router'
import { Button, buttonVariants } from '@/components/ui/button'
import { Tabs } from '@/components/ui/ChoiceBar'
import { EnterItem } from '@/components/ui/EnterItem'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, emptyClass, pageBarClass, pageTitleClass } from '@/components/ui/styles'
import {
  CaseCard,
  emptyText,
  FIRST_STATUS,
  nextPageErrorMessage,
  type QueueStatus,
  queueErrorMessage,
  useReportQueue,
} from '@/features/moderation'
import { ThemeToggle } from '@/features/theme'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'
import { firstPageOf } from '@/lib/firstPage'
import { SLIDE } from '@/lib/motion'

const TABS: { value: QueueStatus; label: string }[] = [
  { value: 'OPEN', label: 'Abertas' },
  { value: 'RESOLVED', label: 'Resolvidas' },
]

export function ModerationPage() {
  const [status, setStatus] = useState<QueueStatus>(FIRST_STATUS)

  return (
    <>
      <title>Moderação · Fórum</title>
      <div className="flex flex-1 flex-col gap-3">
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
        <Tabs
          legend="Filtro"
          options={TABS}
          chosen={status}
          onChoose={setStatus}
          className="border-b border-border"
        />
        <Queue key={status} status={status} />
        <p className="text-[13px] text-muted-foreground">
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

  return (
    <QueryState query={firstPageOf(queue)} errorMessage={queueErrorMessage}>
      {(data) => {
        const reports = data.pages.flatMap((page) => page.items)
        return (
          <div className="flex flex-col gap-4">
            <AnimatePresence>
              {reports.map((report) => (
                // the cases under a resolved one glide up to its place
                <motion.div key={report.id} layout="position" transition={SLIDE}>
                  <EnterItem>
                    <CaseCard
                      report={report}
                      acting={actingId === report.id}
                      onStartActing={() => setActingId(report.id)}
                      onStopActing={() => setActingId(null)}
                    />
                  </EnterItem>
                </motion.div>
              ))}
              {reports.length === 0 && (
                <motion.div key="empty" layout="position" transition={SLIDE}>
                  <EnterItem>
                    <EmptyQueue status={status} />
                  </EnterItem>
                </motion.div>
              )}
            </AnimatePresence>
            {isFetchNextPageError && (
              <div role="alert" className={cn(boxClass, 'flex flex-col gap-3 p-4 text-sm')}>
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
    <div role="status" className={emptyClass}>
      <div className="text-base font-semibold text-foreground">{title}</div>
      <p>{sentence}</p>
    </div>
  )
}
