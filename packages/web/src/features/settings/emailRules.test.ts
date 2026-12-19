import { expect, test } from 'vitest'
import { typeEnabled, typeLabel, withGlobal, withType } from './emailRules'

const all = {
  enabled: true,
  types: [
    { type: 'REPLY', enabled: true },
    { type: 'MENTION', enabled: true },
    { type: 'MODERATION', enabled: true },
  ],
} as const

test('the global switch changes and no type does', () => {
  const off = withGlobal({ ...all, types: [...all.types] }, false)
  expect(off.enabled).toBe(false)
  expect(off.types).toEqual(all.types)
})

test('one type changes and the others and the global switch stay', () => {
  const next = withType({ ...all, types: [...all.types] }, 'MENTION', false)
  expect(next.enabled).toBe(true)
  expect(next.types.map((t) => [t.type, t.enabled])).toEqual([
    ['REPLY', true],
    ['MENTION', false],
    ['MODERATION', true],
  ])
})

test('a global switch turned off and on again leaves a type that was off, off', () => {
  const start = withType({ ...all, types: [...all.types] }, 'REPLY', false)
  const back = withGlobal(withGlobal(start, false), true)
  expect(typeEnabled(back, 'REPLY')).toBe(false)
  expect(typeEnabled(back, 'MENTION')).toBe(true)
})

test('each type has its sentence', () => {
  expect(['REPLY', 'MENTION', 'MODERATION'].map((t) => typeLabel(t as 'REPLY'))).toEqual([
    'Respostas',
    'Menções',
    'Avisos de moderação',
  ])
})
