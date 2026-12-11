import { expect, test } from 'vitest'
import { courseNameOf, invitesToFill, joinedLabel } from './profileRules'

test('the join date is the month and the year, as written in Portuguese', () => {
  expect(joinedLabel('2026-12-11T16:00:00Z')).toBe('Entrou em dezembro de 2026')
  expect(joinedLabel('2026-03-01T00:00:00Z')).toBe('Entrou em março de 2026')
})

test('the course is found by id, and null when there is none', () => {
  const courses = [{ id: 'c1', name: 'Física' }]
  expect(courseNameOf(courses, 'c1')).toBe('Física')
  expect(courseNameOf(courses, 'other')).toBeNull()
  expect(courseNameOf(courses, null)).toBeNull()
})

test('only the owner is invited, and only while something is empty', () => {
  expect(invitesToFill({ about: null, bio: 'x' }, true)).toBe(true)
  expect(invitesToFill({ about: 'x', bio: null }, true)).toBe(true)
  expect(invitesToFill({ about: 'x', bio: 'y' }, true)).toBe(false)
  expect(invitesToFill({ about: null, bio: null }, false)).toBe(false)
})
