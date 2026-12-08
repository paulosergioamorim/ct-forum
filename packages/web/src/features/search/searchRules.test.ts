import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import {
  nextPageErrorMessage,
  queryOfSubmit,
  rateLimitMessage,
  searchErrorMessage,
  searchStateOf,
} from './searchRules'

test('criterion 1 - no q, or only spaces, is the empty state', () => {
  expect(searchStateOf(null)).toEqual({ kind: 'initial' })
  expect(searchStateOf('')).toEqual({ kind: 'initial' })
  expect(searchStateOf('   ')).toEqual({ kind: 'initial' })
})

test('criterion 6 - one character is refused, with or without spaces around it', () => {
  expect(searchStateOf('a')).toEqual({ kind: 'invalid', title: 'Mais uma letra' })
  expect(searchStateOf('  a  ')).toEqual({ kind: 'invalid', title: 'Mais uma letra' })
})

test('criterion 6 - two characters and a hundred are searched, a hundred and one are refused', () => {
  expect(searchStateOf('ab')).toEqual({ kind: 'ready', q: 'ab' })
  expect(searchStateOf('a'.repeat(100))).toEqual({ kind: 'ready', q: 'a'.repeat(100) })
  expect(searchStateOf('a'.repeat(101)).kind).toBe('invalid')
})

test('criterion 3 - the text sent is the trimmed one', () => {
  expect(searchStateOf('  cálculo ')).toEqual({ kind: 'ready', q: 'cálculo' })
})

test('criteria 2 and 7 - a submit writes the trimmed text, and nothing for an empty field', () => {
  expect(queryOfSubmit('  cálculo ')).toBe('cálculo')
  expect(queryOfSubmit('   ')).toBeNull()
  expect(queryOfSubmit('')).toBeNull()
})

function rateLimited(retryAfter: string | null) {
  const headers = new Headers()
  if (retryAfter !== null) headers.set('Retry-After', retryAfter)
  return new ResponseError({
    data: { status: 429, title: 't', code: 'rate_limited', detail: 'd' },
    status: 429,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers,
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 17 - a 429 says in how many seconds to try again, in the singular for one', () => {
  expect(rateLimitMessage(rateLimited('12'))).toBe('Muitas buscas. Tente de novo em 12 segundos.')
  expect(rateLimitMessage(rateLimited('1'))).toBe('Muitas buscas. Tente de novo em 1 segundo.')
})

test('criterion 17 - a 429 with no usable Retry-After says "em instantes"', () => {
  expect(rateLimitMessage(rateLimited(null))).toBe('Muitas buscas. Tente de novo em instantes.')
  expect(rateLimitMessage(rateLimited('0'))).toBe('Muitas buscas. Tente de novo em instantes.')
  expect(rateLimitMessage(rateLimited('soon'))).toBe('Muitas buscas. Tente de novo em instantes.')
})

test('criteria 16 and 17 - an error that is not a 429 has no rate limit sentence', () => {
  expect(rateLimitMessage(new Error('boom'))).toBeUndefined()
})

test('criteria 16-18 - the first page shows the detail, or the 429 sentence', () => {
  expect(searchErrorMessage(rateLimited('5'))).toBe('Muitas buscas. Tente de novo em 5 segundos.')
  expect(searchErrorMessage(new Error('boom'))).toBe('Sem conexão com o servidor.')
})

test('criterion 18 - a later page that fails says it could not load more, or the 429 sentence', () => {
  expect(nextPageErrorMessage(new Error('boom'))).toBe('Não foi possível carregar mais posts.')
  expect(nextPageErrorMessage(rateLimited('3'))).toBe('Muitas buscas. Tente de novo em 3 segundos.')
})
