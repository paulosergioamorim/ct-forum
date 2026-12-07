import { expect, test } from 'vitest'
import { canAccess, ROUTE_ROLES } from './access'

const roles = { student: ['STUDENT'], moderator: ['MODERATOR'], admin: ['ADMIN'] }

test('STUDENT opens neither /admin nor /moderation', () => {
  expect(canAccess(ROUTE_ROLES['/admin'], roles.student)).toBe(false)
  expect(canAccess(ROUTE_ROLES['/moderation'], roles.student)).toBe(false)
})

test('MODERATOR opens /moderation but not /admin', () => {
  expect(canAccess(ROUTE_ROLES['/moderation'], roles.moderator)).toBe(true)
  expect(canAccess(ROUTE_ROLES['/admin'], roles.moderator)).toBe(false)
})

test('ADMIN opens both', () => {
  expect(canAccess(ROUTE_ROLES['/moderation'], roles.admin)).toBe(true)
  expect(canAccess(ROUTE_ROLES['/admin'], roles.admin)).toBe(true)
})

test('a user with no roles opens nothing guarded', () => {
  expect(canAccess(ROUTE_ROLES['/moderation'], [])).toBe(false)
})
