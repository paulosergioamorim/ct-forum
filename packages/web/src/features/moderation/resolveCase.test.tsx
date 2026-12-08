import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { useResolveCase } from './resolveCase'

const resolveReportCase = vi.hoisted(() => vi.fn())
vi.mock('@/api/generated/clients/resolveReportCase', () => ({ resolveReportCase }))

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

let client = new QueryClient()
function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  resolveReportCase.mockReset()
  toasts.success.mockReset()
  toasts.error.mockReset()
  client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
})

function refusal(status: number, code: string, retryAfter?: string) {
  const headers = new Headers()
  if (retryAfter) headers.set('Retry-After', retryAfter)
  return new ResponseError({
    data: { status, title: 't', code, detail: 'detalhe do servidor' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers,
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

function answer(result: Promise<unknown>) {
  return { unwrap: () => result }
}

test('criterion 17 - dismissing sends DISMISSED with no reason, and the lists are read again', async () => {
  resolveReportCase.mockReturnValue(answer(Promise.resolve(undefined)))
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useResolveCase('r1'), { wrapper })
  act(() => result.current.dismiss())
  await waitFor(() => expect(invalidate).toHaveBeenCalled())
  expect(resolveReportCase.mock.calls[0]?.[0]).toMatchObject({
    path: { id: 'r1' },
    body: { outcome: 'DISMISSED' },
  })
  expect(invalidate.mock.calls[0]?.[0]).toEqual({ queryKey: [{ url: '/api/v1/moderation/reports' }] })
})

test('criterion 20 - removing sends ACTIONED with the reason', async () => {
  resolveReportCase.mockReturnValue(answer(Promise.resolve(undefined)))
  const { result } = renderHook(() => useResolveCase('r1'), { wrapper })
  act(() => result.current.removeContent('conteúdo ofensivo'))
  await waitFor(() => expect(resolveReportCase).toHaveBeenCalled())
  expect(resolveReportCase.mock.calls[0]?.[0]).toMatchObject({
    body: { outcome: 'ACTIONED', reason: 'conteúdo ofensivo' },
  })
})

test.each([
  [refusal(409, 'report_already_resolved'), 'Outra pessoa da moderação já resolveu esta denúncia.'],
  [refusal(409, 'content_removed'), 'O conteúdo já foi removido. Dispense a denúncia.'],
  [refusal(404, 'report_not_found'), 'detalhe do servidor'],
  [refusal(403, 'forbidden'), 'detalhe do servidor'],
  [refusal(429, 'rate_limited', '30'), 'Muitas ações em pouco tempo. Tente de novo em 30 segundos.'],
])('criteria 22-25 - a refusal says its sentence', async (error, sentence) => {
  resolveReportCase.mockReturnValue(answer(Promise.reject(error)))
  const { result } = renderHook(() => useResolveCase('r1'), { wrapper })
  act(() => result.current.dismiss())
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith(sentence))
  expect(toasts.success).not.toHaveBeenCalled()
})

test('criterion 32 - a resolved case is a toast "Caso resolvido"', async () => {
  resolveReportCase.mockReturnValue(answer(Promise.resolve(undefined)))
  const { result } = renderHook(() => useResolveCase('r1'), { wrapper })
  act(() => result.current.dismiss())
  await waitFor(() => expect(toasts.success).toHaveBeenCalledWith('Caso resolvido'))
})

test('criterion 22 - a case somebody else resolved leaves the card on screen: the lists are only marked stale', async () => {
  resolveReportCase.mockReturnValue(answer(Promise.reject(refusal(409, 'report_already_resolved'))))
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useResolveCase('r1'), { wrapper })
  act(() => result.current.dismiss())
  await waitFor(() => expect(invalidate).toHaveBeenCalled())
  expect(invalidate.mock.calls[0]?.[0]).toMatchObject({ refetchType: 'none' })
})

test('criterion 23 - content that is already gone reads the lists again now, so the card says "já removido"', async () => {
  resolveReportCase.mockReturnValue(answer(Promise.reject(refusal(409, 'content_removed'))))
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const { result } = renderHook(() => useResolveCase('r1'), { wrapper })
  act(() => result.current.removeContent('motivo'))
  await waitFor(() => expect(invalidate).toHaveBeenCalled())
  expect(invalidate.mock.calls[0]?.[0]).toEqual({ queryKey: [{ url: '/api/v1/moderation/reports' }] })
})
