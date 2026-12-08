import { expect, test } from 'vitest'
import { REASON_ERROR, validReason } from './reasonRules'

test('criterion 19 - a reason is 3 to 300 characters once trimmed, and is sent trimmed', () => {
  expect(validReason('ab')).toBeNull()
  expect(validReason('abc')).toBe('abc')
  expect(validReason('a'.repeat(300))).toBe('a'.repeat(300))
  expect(validReason('a'.repeat(301))).toBeNull()
  expect(validReason('     ')).toBeNull()
  expect(validReason('  spam  ')).toBe('spam')
  expect(validReason(` ab${' '.repeat(5)}`)).toBeNull()
})

test('criterion 19 - the sentence for a reason that cannot be sent', () => {
  expect(REASON_ERROR).toBe('Informe um motivo com 3 a 300 caracteres.')
})
