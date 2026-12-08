import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { useNotifications, useReadAllNotifications, useReadNotification } from './notifications'

const markNotificationRead = vi.hoisted(() => vi.fn())
const markAllNotificationsRead = vi.hoisted(() => vi.fn())
const listNotifications = vi.hoisted(() => vi.fn())
vi.mock('@/api/generated/clients/markNotificationRead', () => ({ markNotificationRead }))
vi.mock('@/api/generated/clients/markAllNotificationsRead', () => ({ markAllNotificationsRead }))
vi.mock('@/api/generated/clients/listNotifications', () => ({ listNotifications }))

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

let client = new QueryClient()
function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  markNotificationRead.mockReset()
  markAllNotificationsRead.mockReset()
  listNotifications.mockReset()
  toasts.error.mockReset()
  client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
})

function refusal(status: number, code: string) {
  return new ResponseError({
    data: { status, title: 't', code, detail: 'detalhe do servidor' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 18 - a notification read on 204 refetches the lists and the count of the bell', async () => {
  markNotificationRead.mockReturnValue({ unwrap: () => Promise.resolve(undefined) })
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useReadNotification(), { wrapper })
  act(() => result.current('n1'))
  await waitFor(() => expect(invalidate).toHaveBeenCalledTimes(2))
  expect(markNotificationRead.mock.calls[0]?.[0]).toMatchObject({ path: { id: 'n1' } })
  expect(invalidate.mock.calls.map((call) => call[0])).toEqual([
    { queryKey: [{ url: '/api/v1/notifications' }] },
    { queryKey: [{ url: '/api/v1/notifications/unread-count' }] },
  ])
  expect(toasts.error).not.toHaveBeenCalled()
})

test.each([
  ['user_banned', 403],
  ['notification_not_found', 404],
])('criterion 19 - a refusal (%s) is a toast and refetches nothing', async (code, status) => {
  markNotificationRead.mockReturnValue({ unwrap: () => Promise.reject(refusal(status, code)) })
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useReadNotification(), { wrapper })
  act(() => result.current('n1'))
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith('detalhe do servidor'))
  expect(invalidate).not.toHaveBeenCalled()
})

test('criterion 23 - marking all read on 204 refetches the lists and the count of the bell', async () => {
  markAllNotificationsRead.mockReturnValue({ unwrap: () => Promise.resolve(undefined) })
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useReadAllNotifications(), { wrapper })
  act(() => result.current.readAll())
  await waitFor(() => expect(invalidate).toHaveBeenCalledTimes(2))
  expect(invalidate.mock.calls.map((call) => call[0])).toEqual([
    { queryKey: [{ url: '/api/v1/notifications' }] },
    { queryKey: [{ url: '/api/v1/notifications/unread-count' }] },
  ])
})

test('criterion 26 - a refused "Marcar todas" is a toast and refetches nothing', async () => {
  markAllNotificationsRead.mockReturnValue({ unwrap: () => Promise.reject(refusal(403, 'user_banned')) })
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useReadAllNotifications(), { wrapper })
  act(() => result.current.readAll())
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith('detalhe do servidor'))
  expect(invalidate).not.toHaveBeenCalled()
})

test.each([
  ['ALL', false],
  ['UNREAD', true],
] as const)('criteria 22 and 3 - the tab %s asks the API with unread=%s', async (tab, unread) => {
  listNotifications.mockReturnValue({ unwrap: () => Promise.resolve({ items: [], nextCursor: null }) })
  renderHook(() => useNotifications(tab), { wrapper })
  await waitFor(() => expect(listNotifications).toHaveBeenCalled())
  expect(listNotifications.mock.calls[0]?.[0].query).toMatchObject({ unread, limit: 20 })
})
