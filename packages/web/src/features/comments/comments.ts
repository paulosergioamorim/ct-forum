import { infiniteQueryOptions, useInfiniteQuery } from '@tanstack/react-query'
import { listComments } from '@/api/generated/clients/listComments'

/** The comment roots of a post, a page at a time by `nextCursor`; each root comes with its whole subtree. */
export function commentsQueryOptions(postId: string) {
  return infiniteQueryOptions({
    queryKey: [{ url: '/api/v1/posts/comments' }, postId],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam, signal }) =>
      listComments({ path: { postId }, query: { cursor: pageParam }, signal, throwOnError: true }).unwrap(),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

export function useComments(postId: string) {
  return useInfiniteQuery(commentsQueryOptions(postId))
}
