import { beforeEach, expect, test, vi } from 'vitest'
import { preload } from './preload'
import { queryClient } from './queryClient'

beforeEach(() => queryClient.clear())

function options(queryFn: () => Promise<string>) {
  return { queryKey: ['preload-test'], queryFn }
}

test('waits for the first answer and leaves it in the cache of the page', async () => {
  await preload(options(() => Promise.resolve('data')))
  expect(queryClient.getQueryData(['preload-test'])).toBe('data')
})

test('a refusal does not reject: the page shows it from its own query', async () => {
  await expect(preload(options(() => Promise.reject(new Error('404'))))).resolves.toBeNull()
})

test('stale cached data answers at once and is read again behind it', async () => {
  queryClient.setQueryData(['preload-test'], 'old')
  const queryFn = vi.fn(() => new Promise<string>(() => {}))
  await expect(preload({ ...options(queryFn), staleTime: 0 })).resolves.toBe('old')
  expect(queryFn).toHaveBeenCalledOnce()
})
