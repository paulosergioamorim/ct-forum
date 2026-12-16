type PagedQuery<T> = {
  data: T | undefined
  error: unknown
  isPending: boolean
  isFetchNextPageError: boolean
  refetch: () => unknown
}

/**
 * A paged list as `QueryState` reads it. A failed later page is an error of the query too, but it leaves the items on
 * screen: only a failed first page replaces them with the error.
 */
export function firstPageOf<T>(query: PagedQuery<T>) {
  return {
    data: query.data,
    error: query.isFetchNextPageError ? null : query.error,
    isPending: query.isPending,
    refetch: query.refetch,
  }
}
