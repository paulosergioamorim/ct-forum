import { expect, test } from 'vitest'
import { relativeTime } from './relativeTime'

const now = Date.parse('2026-12-07T12:00:00Z')
const ago = (minutes: number) => new Date(now - minutes * 60_000).toISOString()

test.each([
  [0, 'agora'],
  [59, 'há 59 min'],
  [60, 'há 1 h'],
  [23 * 60, 'há 23 h'],
  [24 * 60, 'há 1 dia'],
  [3 * 24 * 60, 'há 3 dias'],
])('%i minutes ago reads "%s"', (minutes, text) => {
  expect(relativeTime(ago(minutes), now)).toBe(text)
})

test('an instant a little in the future (clock skew) reads "agora"', () => {
  expect(relativeTime(ago(-2), now)).toBe('agora')
})
