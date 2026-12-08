import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import { rateLimitMessage } from './rateLimit'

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

test('a 429 says in how many seconds to try again, in the singular for one', () => {
  expect(rateLimitMessage(rateLimited('12'), 'Muitas buscas.')).toBe(
    'Muitas buscas. Tente de novo em 12 segundos.',
  )
  expect(rateLimitMessage(rateLimited('1'), 'Muitas buscas.')).toBe(
    'Muitas buscas. Tente de novo em 1 segundo.',
  )
})

test('a 429 with no usable Retry-After says "em instantes"', () => {
  expect(rateLimitMessage(rateLimited(null), 'Muitas buscas.')).toBe(
    'Muitas buscas. Tente de novo em instantes.',
  )
  expect(rateLimitMessage(rateLimited('0'), 'Muitas buscas.')).toBe(
    'Muitas buscas. Tente de novo em instantes.',
  )
  expect(rateLimitMessage(rateLimited('soon'), 'Muitas buscas.')).toBe(
    'Muitas buscas. Tente de novo em instantes.',
  )
})

test('an error that is not a 429 has no rate limit sentence', () => {
  expect(rateLimitMessage(new Error('boom'), 'Muitas buscas.')).toBeUndefined()
})
