import { expect, test } from 'vitest'
import { applyVoteToPages, applyVoteToTree, withVote } from './voteCache'

const post = (id: string, score = 5, myVote = 0) => ({ id, score, myVote, title: id })

test('criterion 16 - the answer replaces score and myVote of that item only', () => {
  expect(withVote(post('a'), 'a', { score: 6, myVote: 1 })).toEqual({ ...post('a'), score: 6, myVote: 1 })
  const other = post('b')
  expect(withVote(other, 'a', { score: 6, myVote: 1 })).toBe(other)
})

test('criterion 16 - the post is replaced wherever it sits in the pages of the feed', () => {
  const data = {
    pages: [{ items: [post('a'), post('b')] }, { items: [post('c')] }],
    pageParams: [undefined, 'x'],
  }
  const next = applyVoteToPages(data, 'c', { score: 3, myVote: -1 })
  expect(next?.pages.flatMap((page) => page.items)).toEqual([
    post('a'),
    post('b'),
    { ...post('c'), score: 3, myVote: -1 },
  ])
  expect(next?.pageParams).toEqual([undefined, 'x'])
})

test('criterion 16 - nothing cached yet stays nothing', () => {
  expect(applyVoteToPages(undefined, 'a', { score: 1, myVote: 1 })).toBeUndefined()
  expect(applyVoteToTree(undefined, 'a', { score: 1, myVote: 1 })).toBeUndefined()
})

test('criterion 16 - a reply at any depth of the tree takes the new score and myVote', () => {
  const tree = {
    pages: [
      {
        items: [
          { ...post('r1'), replies: [{ ...post('r2'), replies: [{ ...post('r3', 9, 1), replies: [] }] }] },
          { ...post('r4'), replies: [] },
        ],
      },
    ],
  }
  const next = applyVoteToTree(tree, 'r3', { score: 8, myVote: 0 })
  const [root, other] = next?.pages.flatMap((page) => page.items) ?? []
  expect(root?.replies?.[0]?.replies?.[0]).toMatchObject({ id: 'r3', score: 8, myVote: 0 })
  expect(other).toEqual({ ...post('r4'), replies: [] })
  expect(tree.pages.flatMap((page) => page.items).at(0)?.replies?.[0]?.replies?.[0]?.score).toBe(9)
})
