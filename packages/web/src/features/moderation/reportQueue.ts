import { infiniteQueryOptions, useInfiniteQuery } from '@tanstack/react-query'
import { listReportCases } from '@/api/generated/clients/listReportCases'

const PAGE_SIZE = 20

export type QueueStatus = 'OPEN' | 'RESOLVED'

/** The cases of one tab of the queue, a page at a time by `nextCursor`. */
export function reportQueueQueryOptions(status: QueueStatus) {
  return infiniteQueryOptions({
    queryKey: [{ url: '/api/v1/moderation/reports' }, status],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam, signal }) =>
      listReportCases({
        query: { status, cursor: pageParam, limit: PAGE_SIZE },
        signal,
        throwOnError: true,
      }).unwrap(),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

export function useReportQueue(status: QueueStatus) {
  return useInfiniteQuery(reportQueueQueryOptions(status))
}
