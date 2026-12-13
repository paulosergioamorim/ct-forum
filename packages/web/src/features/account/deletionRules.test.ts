import { expect, test, vi } from 'vitest'
import { longDate, scheduledSentence, toDeletionRequest } from './deletionRules'

// off UTC, so that reading the date in UTC instead of the local one fails on CI too
vi.stubEnv('TZ', 'America/Sao_Paulo')

test('criterion 9 - sends the nickname without the spaces at its ends, in the case typed', () => {
  expect(toDeletionRequest({ nickname: '  Bia_Rocha ', eraseContent: true })).toEqual({
    nickname: 'Bia_Rocha',
    eraseContent: true,
  })
  expect(toDeletionRequest({ nickname: 'bia' }).eraseContent).toBe(false)
})

test('criterion 12 - the date is the local one of effectiveAt, in full', () => {
  const lateEvening = new Date(2026, 11, 13, 23, 30).toISOString()
  expect(longDate(lateEvening)).toBe('13 de dezembro de 2026')
  const justAfterMidnight = new Date(2026, 0, 1, 0, 30).toISOString()
  expect(longDate(justAfterMidnight)).toBe('1 de janeiro de 2026')
})

test('criterion 12 - says what happens to the texts', () => {
  expect(scheduledSentence(true)).toBe(
    'Até lá tudo funciona normalmente. Textos e comentários serão apagados.',
  )
  expect(scheduledSentence(false)).toBe(
    'Até lá tudo funciona normalmente. Textos e comentários ficarão como “usuário removido”.',
  )
})
