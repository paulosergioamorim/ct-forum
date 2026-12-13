import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactNode } from 'react'
import { ResponseError } from '@/api/client'

/** What a generated client answers: the call is read with `unwrap`. */
export function answer(result: unknown) {
  return { unwrap: () => Promise.resolve(result) }
}

/** A call still on its way. */
export function unanswered() {
  return { unwrap: () => new Promise(() => {}) }
}

export function refused(status: number, code: string, headers: Record<string, string> = {}) {
  const error = new ResponseError({
    data: { status, title: 't', code, detail: 'Detalhe.' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(headers),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
  return { unwrap: () => Promise.reject(error) }
}

export function show(card: ReactNode) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(<QueryClientProvider client={client}>{card}</QueryClientProvider>)
  return client
}
