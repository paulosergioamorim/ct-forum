import { expect, test } from 'vitest'
import { returnToOf } from './returnTo'

test('the path the visitor asked for is kept', () => {
  expect(returnToOf({ returnTo: '/posts/abc?x=1' })).toBe('/posts/abc?x=1')
})

test('no state, an empty state or something that is not a path goes to /', () => {
  expect(returnToOf(undefined)).toBe('/')
  expect(returnToOf(null)).toBe('/')
  expect(returnToOf({})).toBe('/')
  expect(returnToOf({ returnTo: 'https://evil.example' })).toBe('/')
  expect(returnToOf({ returnTo: '//evil.example' })).toBe('/')
})
