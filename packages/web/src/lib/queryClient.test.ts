import { QueryObserver } from '@tanstack/react-query'
import { beforeEach, expect, test, vi } from 'vitest'
import { preload } from './preload'
import { queryClient } from './queryClient'

beforeEach(() => queryClient.clear())

test('a page that mounts right after its loader does not ask again for what the loader read', async () => {
  const queryFn = vi.fn(() => Promise.resolve('data'))
  const options = { queryKey: ['client-test'], queryFn }

  await preload(options)
  const unsubscribe = new QueryObserver(queryClient, options).subscribe(() => {})
  await vi.waitFor(() => expect(queryClient.isFetching()).toBe(0))
  unsubscribe()

  expect(queryFn).toHaveBeenCalledOnce()
})
