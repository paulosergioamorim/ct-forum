import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter } from 'react-router'
import { ResponseError } from '@/api/client'

/** What a generated client answers: the call is read with `unwrap`. */
export function answer(result: unknown) {
  return { unwrap: () => Promise.resolve(result) }
}

export function refused(status: number, code: string) {
  const error = new ResponseError({
    data: { status, title: 't', code, detail: 'Detalhe.' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
  return { unwrap: () => Promise.reject(error) }
}

export function show(screen: ReactNode) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{screen}</MemoryRouter>
    </QueryClientProvider>,
  )
  return client
}
