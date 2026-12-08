import { Link } from 'react-router'
import { Button, buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import {
  listErrorMessage,
  NotificationCard,
  nextPageErrorMessage,
  useNotifications,
  useReadNotification,
} from '@/features/notifications'
import { ThemeToggle } from '@/features/theme'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'

export function NotificationsPage() {
  return (
    <>
      <title>Notificações · Fórum</title>
      <div className="flex flex-1 flex-col gap-4.5">
        <div className="sticky top-0 z-10 -mx-4 -mt-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:border-0 lg:bg-transparent lg:p-0">
          <Link
            to="/"
            aria-label="Voltar ao feed"
            className={cn(buttonVariants({ size: 'icon' }), 'no-underline lg:hidden')}
          >
            <ArrowLeftIcon />
          </Link>
          <h1 className="flex-1 text-[22px] font-semibold tracking-tight">Notificações</h1>
          <div className="lg:hidden">
            <ThemeToggle />
          </div>
        </div>
        <NotificationList />
      </div>
    </>
  )
}

function NotificationList() {
  const notifications = useNotifications()
  const read = useReadNotification()
  const { hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = notifications
  const loadMore = async () => {
    if (!hasNextPage || isFetchingNextPage || isFetchNextPageError) return
    const result = await fetchNextPage()
    if (result.isError) notify.error(nextPageErrorMessage(result.error))
  }
  const retryLoadMore = async () => {
    const result = await fetchNextPage()
    if (result.isError) notify.error(nextPageErrorMessage(result.error))
  }
  const endRef = useNearEnd(() => void loadMore())
  // a failed later page leaves the cards on screen; only a failed first page replaces them with the error
  const firstPage = {
    data: notifications.data,
    error: isFetchNextPageError ? null : notifications.error,
    isPending: notifications.isPending,
    refetch: notifications.refetch,
  }

  return (
    <QueryState query={firstPage} errorMessage={listErrorMessage}>
      {(data) => {
        const items = data.pages.flatMap((page) => page.items)
        if (items.length === 0)
          return <Empty title="Nenhuma notificação" sentence="Respostas e menções aparecem aqui." />
        return (
          <div className="flex flex-col gap-3.5">
            {items.map((item) => (
              <NotificationCard
                key={item.id}
                notification={item}
                onOpen={() => {
                  if (!item.read) read(item.id)
                }}
              />
            ))}
            {isFetchNextPageError && (
              <Button className="self-start" onClick={() => void retryLoadMore()}>
                Carregar mais
              </Button>
            )}
            {isFetchingNextPage && <Loading />}
            {hasNextPage && <div ref={endRef} aria-hidden="true" className="h-px" />}
          </div>
        )
      }}
    </QueryState>
  )
}

function Empty({ title, sentence }: { title: string; sentence: string }) {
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
