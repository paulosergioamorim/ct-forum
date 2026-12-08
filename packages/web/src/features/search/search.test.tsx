import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { expect, test, vi } from 'vitest'
import { useSearch } from './search'

let client = new QueryClient()
const searchPosts = vi.hoisted(() => vi.fn())
vi.mock('@/api/generated/clients/searchPosts', () => ({ searchPosts }))

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

function answer(page: unknown) {
  return { unwrap: () => Promise.resolve(page) }
}

test('criteria 12 and 15 - it asks q, the category id and 20 per page, then the cursor of the last page', async () => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  searchPosts.mockReturnValueOnce(answer({ items: [{ id: 'a' }], nextCursor: 'next' }))
  const { result } = renderHook(() => useSearch({ q: 'cálculo', categoryId: 'c1' }), { wrapper })
  await waitFor(() => expect(result.current.data?.pages.length).toBe(1))
  expect(searchPosts.mock.calls[0]?.[0].query).toEqual({
    q: 'cálculo',
    categoryId: 'c1',
    cursor: undefined,
    limit: 20,
  })
  searchPosts.mockReturnValueOnce(answer({ items: [{ id: 'b' }], nextCursor: null }))
  await result.current.fetchNextPage()
  await waitFor(() => expect(result.current.data?.pages.length).toBe(2))
  expect(searchPosts.mock.calls[1]?.[0].query.cursor).toBe('next')
  expect(result.current.hasNextPage).toBe(false)
})

test('criterion 18 - when a later page fails the first page stays in data and isFetchNextPageError is set', async () => {
  searchPosts.mockReset()
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  searchPosts.mockReturnValueOnce(answer({ items: [{ id: 'a' }], nextCursor: 'next' }))
  const { result } = renderHook(() => useSearch({ q: 'cálculo' }), { wrapper })
  await waitFor(() => expect(result.current.data?.pages.length).toBe(1))
  searchPosts.mockReturnValueOnce({ unwrap: () => Promise.reject(new Error('boom')) })
  const after = await result.current.fetchNextPage()
  // the observer's own answer to the failed call: the first page is kept and the failure is the next page's
  expect(after.isFetchNextPageError).toBe(true)
  expect(after.data?.pages.length).toBe(1)
  expect(after.error).toBeTruthy()
})
