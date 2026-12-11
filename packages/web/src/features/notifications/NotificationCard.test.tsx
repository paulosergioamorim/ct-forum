import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { expect, test, vi } from 'vitest'
import type { NotificationResponse } from '@/api/generated/types/NotificationResponse'
import { NotificationCard } from './NotificationCard'

const notification = {
  id: 'n1',
  type: 'REPLY',
  sourceType: 'COMMENT',
  sourceId: 'k1',
  postId: 'p1',
  actor: { id: 'u9', nickname: 'ana', avatarUrl: 'https://f/a.jpg' },
  preview: 'texto',
  replyTo: 'POST',
  status: 'ACTIVE',
  read: false,
  createdAt: new Date().toISOString(),
} as NotificationResponse

test('criterion 31 - the photo and the nickname of the actor lead to /users/:id, the card to the post', () => {
  const { container } = render(
    <MemoryRouter>
      <NotificationCard notification={notification} onOpen={vi.fn()} />
    </MemoryRouter>,
  )
  expect(screen.getByRole('link', { name: '@ana' }).getAttribute('href')).toBe('/users/u9')
  expect(container.querySelector('a[href="/users/u9"] img')?.getAttribute('src')).toBe('https://f/a.jpg')
  expect(screen.getByRole('link', { name: /respondeu/ }).getAttribute('href')).toBe('/posts/p1')
})
