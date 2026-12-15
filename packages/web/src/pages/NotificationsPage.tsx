import { useState } from 'react'
import { Link } from 'react-router'
import { useGetUnreadNotificationCount } from '@/api/generated/hooks/useGetUnreadNotificationCount'
import { Button, buttonVariants } from '@/components/ui/button'
import { Tabs } from '@/components/ui/ChoiceBar'
import { EnterItem } from '@/components/ui/EnterItem'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { emptyClass, listClass, pageBarClass, pageTitleClass } from '@/components/ui/styles'
import {
  emptyText,
  listErrorMessage,
  NotificationCard,
  type NotificationTab,
  nextPageErrorMessage,
  unreadTabLabel,
  useNotifications,
  useReadAllNotifications,
  useReadNotification,
} from '@/features/notifications'
import { ThemeToggle } from '@/features/theme'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'

export function NotificationsPage() {
  const [tab, setTab] = useState<NotificationTab>('ALL')
  const unreadCount = useGetUnreadNotificationCount().data?.count
  const { pending, readAll } = useReadAllNotifications()
  const tabs: { value: NotificationTab; label: string }[] = [
    { value: 'ALL', label: 'Todas' },
    { value: 'UNREAD', label: unreadTabLabel(unreadCount) },
  ]

  return (
    <>
      <title>Notificações · Fórum</title>
      <div className="flex flex-1 flex-col gap-3">
        <div className={pageBarClass}>
          <Link
            to="/"
            aria-label="Voltar ao feed"
            className={cn(buttonVariants({ size: 'icon' }), 'no-underline md:hidden')}
          >
            <ArrowLeftIcon />
          </Link>
          <h1 className={pageTitleClass}>Notificações</h1>
          <div className="md:hidden">
            <ThemeToggle />
          </div>
        </div>
        <div className="flex items-center gap-2 border-b border-border">
          <Tabs legend="Filtro" options={tabs} chosen={tab} onChoose={setTab} className="flex-1" />
          <Button
            variant="ghost"
            className="disabled:opacity-50"
            disabled={!unreadCount || pending}
            onClick={readAll}
          >
            Marcar todas
          </Button>
        </div>
        <NotificationList key={tab} tab={tab} />
      </div>
    </>
  )
}

function NotificationList({ tab }: { tab: NotificationTab }) {
  const notifications = useNotifications(tab)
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
        if (data.pages.every((page) => page.items.length === 0)) return <Empty {...emptyText(tab)} />
        return (
          <div className="flex flex-col gap-3">
            <div className={listClass}>
              {data.pages.flatMap((page) =>
                page.items.map((item, index) => (
                  <EnterItem key={item.id} index={index}>
                    <NotificationCard
                      notification={item}
                      onOpen={() => {
                        if (!item.read) read(item.id)
                      }}
                    />
                  </EnterItem>
                )),
              )}
            </div>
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
    <div role="status" className={emptyClass}>
      <div className="text-base font-semibold text-foreground">{title}</div>
      <p>{sentence}</p>
    </div>
  )
}
