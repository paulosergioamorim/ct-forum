import { expect, test } from 'vitest'
import { badgesOf, canReply, flatten, formatSize, indentLevel, placeholderOf } from './commentTree'

test.each([
  [1, 0],
  [2, 1],
  [3, 2],
  [4, 2],
  [6, 2],
])('depth %i is at indent level %i', (depth, level) => {
  expect(indentLevel(depth)).toBe(level)
})

test('a reply is offered up to depth 5 and not at 6, where the API refuses with max_depth_exceeded', () => {
  expect(canReply(5)).toBe(true)
  expect(canReply(6)).toBe(false)
})

test('the tree is listed depth first, each comment before its replies', () => {
  type C = { id: string; replies?: C[] }
  const tree: C[] = [
    { id: '1', replies: [{ id: '2', replies: [{ id: '3' }] }] },
    { id: '4', replies: [{ id: '5' }] },
    { id: '6' },
  ]
  expect(flatten(tree).map((c) => c.id)).toEqual(['1', '2', '3', '4', '5', '6'])
})

test('deleted and removed content have their own words, active content has none', () => {
  expect(placeholderOf('ACTIVE')).toBeNull()
  expect(placeholderOf('DELETED_BY_AUTHOR')).toBe('[apagado pelo autor]')
  expect(placeholderOf('REMOVED_BY_MODERATOR')).toBe('[removido pela moderação]')
})

test('"autor" is the post author, "você" is the viewer, and an erased author is neither', () => {
  expect(badgesOf({ id: 'a' }, 'a', 'b')).toEqual({ isPostAuthor: true, isMine: false })
  expect(badgesOf({ id: 'b' }, 'a', 'b')).toEqual({ isPostAuthor: false, isMine: true })
  expect(badgesOf({ id: 'a' }, 'a', 'a')).toEqual({ isPostAuthor: true, isMine: true })
  expect(badgesOf(null, undefined, undefined)).toEqual({ isPostAuthor: false, isMine: false })
})

test('sizes read in B, KB and MB', () => {
  expect(formatSize(512)).toBe('512 B')
  expect(formatSize(2048)).toBe('2 KB')
  expect(formatSize(1536)).toBe('1.5 KB')
  expect(formatSize(5 * 1024 * 1024)).toBe('5 MB')
})
