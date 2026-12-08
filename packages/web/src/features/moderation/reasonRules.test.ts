import { expect, test } from 'vitest'
import { REASON_ERROR, reasonResolver } from './reasonRules'

const check = (reason: string) =>
  reasonResolver({ reason }, undefined, { fields: {}, shouldUseNativeValidation: false })

test('criterion 25 - a reason is 3 to 300 characters once trimmed, and is sent trimmed', async () => {
  expect((await check('ab')).errors.reason?.message).toBe(REASON_ERROR)
  expect((await check('abc')).values).toEqual({ reason: 'abc' })
  expect((await check('a'.repeat(300))).values).toEqual({ reason: 'a'.repeat(300) })
  expect((await check('a'.repeat(301))).errors.reason?.message).toBe(REASON_ERROR)
  expect((await check('     ')).errors.reason?.message).toBe(REASON_ERROR)
  expect((await check('  spam  ')).values).toEqual({ reason: 'spam' })
  expect((await check(` ab${' '.repeat(5)}`)).errors.reason?.message).toBe(REASON_ERROR)
})

test('criterion 25 - the sentence for a reason that cannot be sent', () => {
  expect(REASON_ERROR).toBe('Informe um motivo com 3 a 300 caracteres.')
})
