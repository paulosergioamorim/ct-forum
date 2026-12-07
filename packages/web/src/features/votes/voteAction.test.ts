import { expect, test } from 'vitest'
import { isContentRemoved, voteAction, voteRefusal } from './voteAction'

test('criterion 16 - no vote yet, up sends PUT 1 and down sends PUT -1', () => {
  expect(voteAction(0, 1)).toEqual({ method: 'PUT', value: 1 })
  expect(voteAction(0, -1)).toEqual({ method: 'PUT', value: -1 })
})

test('criterion 16 - clicking the value already held takes the vote back (DELETE)', () => {
  expect(voteAction(1, 1)).toEqual({ method: 'DELETE' })
  expect(voteAction(-1, -1)).toEqual({ method: 'DELETE' })
})

test('criterion 16 - clicking the other value switches the vote with PUT', () => {
  expect(voteAction(1, -1)).toEqual({ method: 'PUT', value: -1 })
  expect(voteAction(-1, 1)).toEqual({ method: 'PUT', value: 1 })
})

test('criterion 17 - 429 and 403 have their sentences', () => {
  expect(voteRefusal({ status: 429, code: 'rate_limited' })).toBe(
    'Muitos votos em pouco tempo. Tente de novo em instantes.',
  )
  expect(voteRefusal({ status: 403, code: 'forbidden' })).toBe('Você não pode votar agora.')
})

test('criterion 17 - 409 content_removed has no sentence: the item is reloaded', () => {
  expect(voteRefusal({ status: 409, code: 'content_removed' })).toBeNull()
  expect(isContentRemoved({ status: 409, code: 'content_removed' })).toBe(true)
  expect(isContentRemoved({ status: 409, code: 'other' })).toBe(false)
})
