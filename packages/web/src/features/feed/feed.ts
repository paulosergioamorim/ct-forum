import { infiniteQueryOptions, useInfiniteQuery } from '@tanstack/react-query'
import { listPosts } from '@/api/generated/clients/listPosts'
import { type FeedSort, feedQuery } from './feedParams'

/** The list of the Feed, a page at a time by `nextCursor`; a different category or sort is a different list. */
export function feedQueryOptions(choice: { categoryId?: string; sort: FeedSort }) {
  return infiniteQueryOptions({
    queryKey: [{ url: '/api/v1/posts' }, 'feed', choice.categoryId ?? null, choice.sort],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam, signal }) =>
      listPosts({ query: feedQuery(choice, pageParam), signal, throwOnError: true }).unwrap(),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

export function useFeed(choice: { categoryId?: string; sort: FeedSort }) {
  return useInfiniteQuery(feedQueryOptions(choice))
}
