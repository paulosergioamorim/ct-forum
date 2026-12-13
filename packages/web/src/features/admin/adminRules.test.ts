import { expect, test } from 'vitest'
import { accessText, localDateTime, waitingBand } from './adminRules'

const courses = [
  { id: 'arq', name: 'Arquitetura' },
  { id: 'ele', name: 'Engenharia Elétrica' },
  { id: 'fis', name: 'Física' },
]

test.each([
  [[], 'Aberta a todos os cursos'],
  [['fis'], 'Só Física'],
  [['fis', 'ele'], 'Só Engenharia Elétrica e Física'],
  [['fis', 'arq', 'ele'], 'Só Arquitetura, Engenharia Elétrica e Física'],
])('criterion 20 - the courses %j read "%s"', (ids, text) => {
  expect(accessText(ids, courses)).toBe(text)
})

const NOW = Date.UTC(2026, 11, 13, 12, 0)
const ago = (hours: number, minutes = 0) => new Date(NOW - (hours * 60 + minutes) * 60_000).toISOString()

test.each([
  [ago(3), 'apagada na API há 3 h', false],
  [ago(71, 59), 'apagada na API há 2 dias', false],
  [ago(72), 'apagada na API há 3 dias', true],
])('criterion 33 - erased at %s reads "%s", overdue: %s', (erasedAt, text, overdue) => {
  expect(waitingBand(erasedAt, NOW)).toEqual({ text, overdue })
})

test('criterion 32 - the date and time are written in the local time', () => {
  const local = new Date(2026, 11, 2, 9, 4)
  expect(localDateTime(local.toISOString())).toBe('2 dez 2026, 09:04')
})
