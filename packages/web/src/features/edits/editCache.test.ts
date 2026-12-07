import { expect, test } from 'vitest'
import { applyCommentDeleted, applyCommentEdit, applyPostEdit, applyPostEditToPages } from './editCache'

type C = { id: string; body: string | null; status: string; editedAt: string | null; replies?: C[] }
const c = (id: string, replies: C[] = []): C => ({
  id,
  body: `texto ${id}`,
  status: 'ACTIVE',
  editedAt: null,
  replies,
})
const tree = { pages: [{ items: [c('1', [c('2', [c('3')])]), c('4')] }] }
type Pages<T> = { pages: { items: T[] }[] } | undefined
const roots = <T>(data: Pages<T>) => (data?.pages[0]?.items ?? []) as T[]
const root = (data: Pages<C>, i: number) => roots(data)[i] as C
const child = (node: C) => (node.replies ?? [])[0] as C

test('criterion 23 - the edited comment gets the new body and editedAt at any depth, the others stay', () => {
  const next = applyCommentEdit(tree, '3', { body: 'novo', editedAt: 'agora' })
  expect(child(child(root(next, 0)))).toMatchObject({ body: 'novo', editedAt: 'agora' })
  expect(root(next, 1)).toEqual(root(tree, 1))
  expect(child(child(root(tree, 0))).body).toBe('texto 3')
})

test('criterion 25 - a deleted comment becomes DELETED_BY_AUTHOR without body and keeps its replies', () => {
  const node = child(root(applyCommentDeleted(tree, '2'), 0))
  expect(node).toMatchObject({ status: 'DELETED_BY_AUTHOR', body: null })
  expect(child(node).id).toBe('3')
})

test('criterion 23 - the feed item gets the title and editedAt, the post gets the body too', () => {
  const pages = {
    pages: [
      {
        items: [
          { id: 'p1', title: 'a', editedAt: null },
          { id: 'p2', title: 'b', editedAt: null },
        ],
      },
    ],
  }
  const patch = { title: 'novo', body: 'corpo', editedAt: 'agora' }
  const next = applyPostEditToPages(pages, 'p1', patch)
  expect(roots(next)[0]).toEqual({ id: 'p1', title: 'novo', editedAt: 'agora' })
  expect(roots(next)[1]).toBe(roots(pages)[1])
  expect(applyPostEdit({ id: 'p1', title: 'a', body: 'x' }, patch)).toMatchObject({
    body: 'corpo',
    title: 'novo',
  })
  expect(applyPostEdit(undefined, patch)).toBeUndefined()
})
