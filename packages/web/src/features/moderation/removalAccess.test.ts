import { expect, test } from 'vitest'
import { canRemoveContent } from './removalAccess'

const active = { status: 'ACTIVE', authorId: 'author' }

test.each([
  ['MODERATOR', true],
  ['ADMIN', true],
  ['STUDENT', false],
])(
  'criteria 26 and 27 - %s sees "Remover (moderação)" on active content of someone else: %s',
  (role, sees) => {
    expect(canRemoveContent({ id: 'me', roles: [role] }, active)).toBe(sees)
  },
)

test('criteria 26 and 27 - a moderator does not see it on their own content, which has the owner menu', () => {
  expect(canRemoveContent({ id: 'author', roles: ['MODERATOR'] }, active)).toBe(false)
})

test('criteria 26 and 27 - nor on content that is deleted or removed', () => {
  expect(
    canRemoveContent({ id: 'me', roles: ['MODERATOR'] }, { ...active, status: 'DELETED_BY_AUTHOR' }),
  ).toBe(false)
  expect(
    canRemoveContent({ id: 'me', roles: ['MODERATOR'] }, { ...active, status: 'REMOVED_BY_MODERATOR' }),
  ).toBe(false)
})

test('criteria 26 and 27 - with no answer from getMe yet there is no menu', () => {
  expect(canRemoveContent({}, active)).toBe(false)
})
