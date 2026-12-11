import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { expect, test, vi } from 'vitest'
import type { CommentResponse } from '@/api/generated/types/CommentResponse'
import { CommentItem } from './CommentItem'

vi.mock('@/features/votes', () => ({ VoteBox: () => null }))
vi.mock('@/features/reports', () => ({ ReportButton: () => null }))
vi.mock('@/features/edits', () => ({ CommentEditor: () => null, OwnerMenu: () => null }))
vi.mock('@/features/moderation', () => ({ canRemoveContent: () => false, ModeratorMenu: () => null }))

const comment = {
  id: 'k1',
  postId: 'p1',
  parentId: null,
  depth: 0,
  body: 'olá',
  author: { id: 'u9', nickname: 'ana', avatarUrl: 'https://f/a.jpg' },
  score: 0,
  myVote: 0,
  status: 'ACTIVE',
  createdAt: new Date().toISOString(),
  editedAt: null,
  replies: [],
} as unknown as CommentResponse

test('criterion 31 - the photo and the nickname of the author of a comment lead to /users/:id', () => {
  const { container } = render(
    <MemoryRouter>
      <CommentItem comment={comment} />
    </MemoryRouter>,
  )
  expect(screen.getByRole('link', { name: '@ana' }).getAttribute('href')).toBe('/users/u9')
  expect(container.querySelector('a[href="/users/u9"] img')?.getAttribute('src')).toBe('https://f/a.jpg')
})
