import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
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

const ban = {
  id: 'n2',
  type: 'MODERATION',
  sourceType: 'MODERATION_ACTION',
  sourceId: 'a1',
  postId: null,
  actor: null,
  preview: null,
  replyTo: null,
  status: null,
  moderationAction: 'BAN',
  read: false,
  createdAt: new Date().toISOString(),
} as NotificationResponse

test('S2 criterion 13 - a notice with a post opens it', () => {
  const removal = {
    ...ban,
    postId: 'p7',
    moderationAction: 'REMOVE_POST',
    contentTitle: 'Título',
  } as NotificationResponse
  render(
    <MemoryRouter>
      <NotificationCard notification={removal} onOpen={vi.fn()} />
    </MemoryRouter>,
  )
  expect(screen.getByRole('link', { name: /removeu seu post/ }).getAttribute('href')).toBe('/posts/p7')
})

test('S2 criterion 13 - a notice with no post is not a link and still marks itself read when tapped', async () => {
  const onOpen = vi.fn()
  render(
    <MemoryRouter>
      <NotificationCard notification={ban} onOpen={onOpen} />
    </MemoryRouter>,
  )
  expect(screen.queryByRole('link')).toBeNull()
  await userEvent.click(screen.getByRole('button', { name: 'Sua conta foi suspensa' }))
  expect(onOpen).toHaveBeenCalledOnce()
})
