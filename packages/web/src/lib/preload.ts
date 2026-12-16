import type {
  EnsureInfiniteQueryDataOptions,
  EnsureQueryDataOptions,
  InfiniteData,
  QueryKey,
} from '@tanstack/react-query'
import { queryClient } from './queryClient'

/*
 * A route loader waits for what the first screen needs and never fails: the page reads the same query and already
 * shows its own refusal (QueryState, NotFound), so a rejected loader would only replace that with the router's error
 * screen. Cached data answers at once and is refreshed behind it.
 */

export function preload<TData, TError, TQueryData, TKey extends QueryKey>(
  options: EnsureQueryDataOptions<TData, TError, TQueryData, TKey>,
) {
  return queryClient.ensureQueryData({ ...options, revalidateIfStale: true }).catch(() => null)
}

/** The same for a list read a page at a time: only its first page is waited for. */
export function preloadList<TData, TError, TKey extends QueryKey, TPageParam>(
  options: EnsureInfiniteQueryDataOptions<TData, TError, InfiniteData<TData, TPageParam>, TKey, TPageParam>,
) {
  return queryClient.ensureInfiniteQueryData({ ...options, revalidateIfStale: true }).catch(() => null)
}
