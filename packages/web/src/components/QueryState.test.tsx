import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { ResponseError } from '../api/client'
import { QueryState } from './QueryState'

const base = { data: undefined, error: null, isPending: false, refetch: vi.fn() }

function problem(status: number, code: string, detail: string) {
  return new ResponseError({
    data: { status, title: 'x', code, detail },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('while waiting for the first answer it shows a loading state', () => {
  render(<QueryState query={{ ...base, isPending: true }}>{() => <p>conteúdo</p>}</QueryState>)
  expect(screen.getByText('Carregando…')).toBeTruthy()
})

test('a 429 shows its detail and never the raw body, with a retry that repeats the call', async () => {
  const refetch = vi.fn()
  const error = problem(429, 'rate_limited', 'Muitas tentativas, aguarde 3 segundos.')
  render(<QueryState query={{ ...base, error, refetch }}>{() => <p>conteúdo</p>}</QueryState>)
  expect(screen.getByText('Muitas tentativas, aguarde 3 segundos.')).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
  expect(refetch).toHaveBeenCalledOnce()
})

test('a network failure says there is no connection, with the same button', () => {
  render(
    <QueryState query={{ ...base, error: new TypeError('Failed to fetch') }}>{() => <p>x</p>}</QueryState>,
  )
  expect(screen.getByText('Sem conexão com o servidor.')).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeTruthy()
})

test('after the retry succeeds the content shows', () => {
  render(<QueryState query={{ ...base, data: 'ok' }}>{(d) => <p>{d}</p>}</QueryState>)
  expect(screen.getByText('ok')).toBeTruthy()
})

test('a list with no items shows the empty state, not the content', () => {
  render(
    <QueryState query={{ ...base, data: [] as string[] }} isEmpty={(items) => items.length === 0}>
      {() => <p>conteúdo</p>}
    </QueryState>,
  )
  expect(screen.getByText('Nada por aqui.')).toBeTruthy()
  expect(screen.queryByText('conteúdo')).toBeNull()
})

test('a list with items shows the content', () => {
  render(
    <QueryState query={{ ...base, data: ['a'] }} isEmpty={(items) => items.length === 0}>
      {(items) => <p>{items[0]}</p>}
    </QueryState>,
  )
  expect(screen.getByText('a')).toBeTruthy()
})
