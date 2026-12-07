import { expect, test } from 'vitest'
import { addComment, countComment, uniqueById } from './commentCache'

type C = { id: string; replies?: C[] }
const c = (id: string, replies: C[] = []): C => ({ id, replies })
type Data = { pages: { items: C[]; nextCursor: string | null }[] }

const ids = (items: C[] | undefined) => items?.map((i) => i.id)

test('criterion 18 - a root goes at the end of the last loaded page', () => {
  const data: Data = {
    pages: [
      { items: [c('a')], nextCursor: 'x' },
      { items: [c('b')], nextCursor: null },
    ],
  }
  const out = addComment(data, c('new'), null)
  expect(ids(out?.pages[0]?.items)).toEqual(['a'])
  expect(ids(out?.pages[1]?.items)).toEqual(['b', 'new'])
})

test('criterion 18 - with later pages not loaded the root goes after the loaded ones and nextCursor is kept', () => {
  const data: Data = { pages: [{ items: [c('a')], nextCursor: 'more' }] }
  const out = addComment(data, c('new'), undefined)
  expect(ids(out?.pages[0]?.items)).toEqual(['a', 'new'])
  expect(out?.pages[0]?.nextCursor).toBe('more')
})

test('criterion 19 - a reply goes at the end of the replies of its parent, at any depth', () => {
  const data: Data = {
    pages: [{ items: [c('a'), c('b', [c('b1', [c('b11', [c('old')])])])], nextCursor: null }],
  }
  const out = addComment(data, c('new'), 'b11')
  const b11 = out?.pages[0]?.items[1]?.replies?.[0]?.replies?.[0]
  expect(ids(b11?.replies)).toEqual(['old', 'new'])
  expect(out?.pages[0]?.items[0]).toBe(data.pages[0]?.items[0])
})

test('a reply to a comment that is not loaded changes nothing, and no data stays no data', () => {
  const data: Data = { pages: [{ items: [c('a')], nextCursor: null }] }
  expect(ids(addComment(data, c('new'), 'zzz')?.pages[0]?.items)).toEqual(['a'])
  expect(addComment(undefined, c('new'), null)).toBeUndefined()
})

test('criterion 18 - the post counts one more comment', () => {
  expect(countComment({ commentCount: 2, id: 'p' })).toEqual({ commentCount: 3, id: 'p' })
  expect(countComment(undefined)).toBeUndefined()
})

test('criterion 18 - a root the next page brings back is shown once, where it first appeared', () => {
  const loaded = addComment({ pages: [{ items: [c('a'), c('b')], nextCursor: 'x' }] }, c('new'), null)
  const merged = [...(loaded?.pages.flatMap((p) => p.items) ?? []), c('c'), c('new')]
  expect(ids(uniqueById(merged))).toEqual(['a', 'b', 'new', 'c'])
})
