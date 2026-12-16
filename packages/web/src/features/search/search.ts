import { infiniteQueryOptions, useInfiniteQuery } from '@tanstack/react-query'
import { searchPosts } from '@/api/generated/clients/searchPosts'

const PAGE_SIZE = 20

/** The results of a search, a page at a time by `nextCursor`; another text or category is another list. */
export function searchQueryOptions(choice: { q: string; categoryId?: string }) {
  return infiniteQueryOptions({
    queryKey: [{ url: '/api/v1/posts/search' }, choice.q, choice.categoryId ?? null],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam, signal }) =>
      searchPosts({
        query: { q: choice.q, categoryId: choice.categoryId, cursor: pageParam, limit: PAGE_SIZE },
        signal,
        throwOnError: true,
      }).unwrap(),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

export function useSearch(choice: { q: string; categoryId?: string }) {
  return useInfiniteQuery(searchQueryOptions(choice))
}
