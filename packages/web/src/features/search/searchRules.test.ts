import { expect, test } from 'vitest'
import { queryOfSubmit, searchStateOf } from './searchRules'

test('criterion 1 - no q, or only spaces, is the empty state', () => {
  expect(searchStateOf(null)).toEqual({ kind: 'initial' })
  expect(searchStateOf('')).toEqual({ kind: 'initial' })
  expect(searchStateOf('   ')).toEqual({ kind: 'initial' })
})

test('criterion 6 - one character is refused, with or without spaces around it', () => {
  expect(searchStateOf('a')).toEqual({ kind: 'invalid', title: 'Mais uma letra' })
  expect(searchStateOf('  a  ')).toEqual({ kind: 'invalid', title: 'Mais uma letra' })
})

test('criterion 6 - two characters and a hundred are searched, a hundred and one are refused', () => {
  expect(searchStateOf('ab')).toEqual({ kind: 'ready', q: 'ab' })
  expect(searchStateOf('a'.repeat(100))).toEqual({ kind: 'ready', q: 'a'.repeat(100) })
  expect(searchStateOf('a'.repeat(101)).kind).toBe('invalid')
})

test('criterion 3 - the text sent is the trimmed one', () => {
  expect(searchStateOf('  cálculo ')).toEqual({ kind: 'ready', q: 'cálculo' })
})

test('criteria 2 and 7 - a submit writes the trimmed text, and nothing for an empty field', () => {
  expect(queryOfSubmit('  cálculo ')).toBe('cálculo')
  expect(queryOfSubmit('   ')).toBeNull()
  expect(queryOfSubmit('')).toBeNull()
})
