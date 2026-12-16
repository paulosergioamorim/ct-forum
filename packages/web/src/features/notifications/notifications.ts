import { infiniteQueryOptions, useInfiniteQuery, useQueryClient } from '@tanstack/react-query'
import { listNotifications } from '@/api/generated/clients/listNotifications'
import { getUnreadNotificationCountQueryKey } from '@/api/generated/hooks/useGetUnreadNotificationCount'
import { useMarkAllNotificationsRead } from '@/api/generated/hooks/useMarkAllNotificationsRead'
import { useMarkNotificationRead } from '@/api/generated/hooks/useMarkNotificationRead'
import { notify } from '@/lib/notify'
import { type NotificationTab, readFailureMessage } from './notificationRules'

const PAGE_SIZE = 20
const LISTS = [{ url: '/api/v1/notifications' }]

/** The notifications of the caller (only the unread ones on that tab), a page at a time by `nextCursor`. */
export function notificationsQueryOptions(tab: NotificationTab) {
  return infiniteQueryOptions({
    queryKey: [...LISTS, tab],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam, signal }) =>
      listNotifications({
        query: { cursor: pageParam, limit: PAGE_SIZE, unread: tab === 'UNREAD' },
        signal,
        throwOnError: true,
      }).unwrap(),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

export function useNotifications(tab: NotificationTab) {
  return useInfiniteQuery(notificationsQueryOptions(tab))
}

/**
 * Marks one notification read. The callbacks are the hook's, not the call's, so the lists and the bell are still
 * refetched when the card that was used has left the screen with the post it opened.
 */
export function useReadNotification() {
  const refetchReadState = useRefetchReadState()
  const reading = useMarkNotificationRead({
    mutation: { onSuccess: refetchReadState, onError: (error) => notify.error(readFailureMessage(error)) },
  })

  return (id: string) => reading.mutate({ path: { id } })
}

/** Marks every notification read; a refusal is a toast and the lists stay as they were. */
export function useReadAllNotifications() {
  const refetchReadState = useRefetchReadState()
  const reading = useMarkAllNotificationsRead({
    mutation: { onSuccess: refetchReadState, onError: (error) => notify.error(readFailureMessage(error)) },
  })

  return { pending: reading.isPending, readAll: () => reading.mutate() }
}

/** The lists and the count of the bell say what was read, so both are read again. */
function useRefetchReadState() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: LISTS }),
      queryClient.invalidateQueries({ queryKey: getUnreadNotificationCountQueryKey() }),
    ])
}
