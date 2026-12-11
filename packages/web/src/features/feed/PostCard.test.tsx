import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { expect, test, vi } from 'vitest'
import type { PostSummary } from '@/api/generated/types/PostSummary'
import { PostCard } from './PostCard'

vi.mock('@/features/votes', () => ({ VoteBox: () => null }))

const post = {
  id: 'p1',
  categoryId: 'c1',
  title: 'Um post',
  preview: '',
  author: { id: 'u9', nickname: 'ana', avatarUrl: 'https://f/a.jpg' },
  score: 1,
  myVote: 0,
  status: 'ACTIVE',
  createdAt: new Date().toISOString(),
  commentCount: 0,
  attachmentCount: 0,
} as PostSummary

test('criterion 31 - the photo and the nickname of the author lead to /users/:id', () => {
  const { container } = render(
    <MemoryRouter>
      <PostCard post={post} />
    </MemoryRouter>,
  )
  expect(screen.getByRole('link', { name: '@ana' }).getAttribute('href')).toBe('/users/u9')
  expect(container.querySelector('a[href="/users/u9"] img')?.getAttribute('src')).toBe('https://f/a.jpg')
})

test('criterion 31 - a post without author shows "usuário removido" as plain text', () => {
  render(
    <MemoryRouter>
      <PostCard post={{ ...post, author: null }} />
    </MemoryRouter>,
  )
  expect(screen.getByText('@usuário removido')).toBeTruthy()
  expect(screen.queryByRole('link', { name: '@usuário removido' })).toBeNull()
})
