import { useInfiniteQuery, useQueryClient } from '@tanstack/react-query'
import { listNotifications } from '@/api/generated/clients/listNotifications'
import { getUnreadNotificationCountQueryKey } from '@/api/generated/hooks/useGetUnreadNotificationCount'
import { useMarkNotificationRead } from '@/api/generated/hooks/useMarkNotificationRead'
import { notify } from '@/lib/notify'
import { readFailureMessage } from './notificationRules'

const PAGE_SIZE = 20
const LISTS = [{ url: '/api/v1/notifications' }]

/** The notifications of the caller, a page at a time by `nextCursor`. */
export function useNotifications() {
  return useInfiniteQuery({
    queryKey: [...LISTS, 'all'],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam, signal }) =>
      listNotifications({
        query: { cursor: pageParam, limit: PAGE_SIZE },
        signal,
        throwOnError: true,
      }).unwrap(),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

/**
 * Marks one notification read. The callbacks are the hook's, not the call's, so the lists and the bell are still
 * refetched when the card that was used has left the screen with the post it opened.
 */
export function useReadNotification() {
  const queryClient = useQueryClient()
  const reading = useMarkNotificationRead({
    mutation: {
      onSuccess: () =>
        Promise.all([
          queryClient.invalidateQueries({ queryKey: LISTS }),
          queryClient.invalidateQueries({ queryKey: getUnreadNotificationCountQueryKey() }),
        ]),
      onError: (error) => notify.error(readFailureMessage(error)),
    },
  })

  return (id: string) => reading.mutate({ path: { id } })
}
