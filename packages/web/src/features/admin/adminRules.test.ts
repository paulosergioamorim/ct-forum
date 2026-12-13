import { expect, test } from 'vitest'
import { accessText } from './adminRules'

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
