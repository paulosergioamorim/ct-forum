import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { NotificationsPage } from './NotificationsPage'

function item(n: number, extra: Record<string, unknown> = {}) {
  return {
    id: `n${n}`,
    type: 'REPLY',
    sourceType: 'COMMENT',
    sourceId: `c${n}`,
    postId: `p${n}`,
    actor: { id: 'u1', nickname: 'rafa_lima' },
    preview: `Texto ${n}`,
    replyTo: 'POST',
    status: 'ACTIVE',
    createdAt: new Date(Date.now() - 9 * 60_000).toISOString(),
    read: false,
    ...extra,
  }
}

const screenState = vi.hoisted(() => ({
  state: {} as Record<string, unknown>,
  tabs: [] as string[],
  count: 3 as number | undefined,
  readAll: vi.fn(),
  read: vi.fn(),
  error: vi.fn(),
}))
vi.mock('@/features/notifications/notifications', () => ({
  useNotifications: (tab: string) => {
    screenState.tabs.push(tab)
    return screenState.state
  },
  useReadNotification: () => screenState.read,
  useReadAllNotifications: () => ({ pending: false, readAll: screenState.readAll }),
}))
vi.mock('@/api/generated/hooks/useGetUnreadNotificationCount', () => ({
  useGetUnreadNotificationCount: () => ({
    data: screenState.count === undefined ? undefined : { count: screenState.count },
  }),
}))
vi.mock('@/lib/notify', () => ({ notify: { error: screenState.error, success: vi.fn() } }))

function ready(items: unknown[], extra: Record<string, unknown> = {}) {
  screenState.state = {
    data: { pages: [{ items, nextCursor: null }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
    hasNextPage: false,
    isFetchingNextPage: false,
    isFetchNextPageError: false,
    fetchNextPage: vi.fn(),
    ...extra,
  }
}

beforeEach(() => {
  screenState.read.mockReset()
  screenState.readAll.mockReset()
  screenState.tabs = []
  screenState.count = 3
  screenState.error.mockReset()
  vi.stubGlobal(
    'IntersectionObserver',
    class {
      observe() {}
      disconnect() {}
    },
  )
})

function renderPage() {
  render(
    <MemoryRouter>
      <NotificationsPage />
    </MemoryRouter>,
  )
}

test('criterion 11 - the title is "Notificações" and the back arrow goes to the feed', () => {
  ready([item(1)])
  renderPage()
  expect(screen.getByRole('heading', { name: 'Notificações' })).toBeTruthy()
  expect(screen.getByRole('link', { name: 'Voltar ao feed' }).getAttribute('href')).toBe('/')
})

test('criteria 15 and 16 - a card has its headline, excerpt and age, and "NOVA" only while unread', () => {
  ready([item(1), item(2, { read: true, replyTo: 'COMMENT' })])
  renderPage()
  const [unread, read] = screen.getAllByRole('link', { name: /respondeu/ })
  expect(within(unread as HTMLElement).getByText('@rafa_lima respondeu ao seu post')).toBeTruthy()
  expect(within(unread as HTMLElement).getByText('Texto 1')).toBeTruthy()
  expect(within(unread as HTMLElement).getByText('há 9 min')).toBeTruthy()
  expect(within(unread as HTMLElement).getByText('nova')).toBeTruthy()
  expect(within(read as HTMLElement).getByText('@rafa_lima respondeu ao seu comentário')).toBeTruthy()
  expect(within(read as HTMLElement).queryByText('nova')).toBeNull()
})

test('criterion 15 - content that is gone shows "[conteúdo removido]" and no excerpt', () => {
  ready([item(1, { status: 'REMOVED_BY_MODERATOR', actor: null, preview: null })])
  renderPage()
  expect(screen.getByText('Alguém respondeu ao seu post')).toBeTruthy()
  expect(screen.getByText('[conteúdo removido]')).toBeTruthy()
})

test('criterion 14 - no notification says so', () => {
  ready([])
  renderPage()
  expect(screen.getByText('Nenhuma notificação')).toBeTruthy()
  expect(screen.getByText('Respostas e menções aparecem aqui.')).toBeTruthy()
})

test('criterion 13 - a failed first page shows the error in place with a retry and no toast', async () => {
  const refetch = vi.fn()
  screenState.state = { data: undefined, error: new Error('boom'), isPending: false, refetch }
  renderPage()
  expect(screen.getByRole('alert').textContent).toContain('Sem conexão com o servidor.')
  await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
  expect(refetch).toHaveBeenCalledTimes(1)
  expect(screenState.error).not.toHaveBeenCalled()
})

test('criterion 18 - opening an unread card leads to its post and asks to mark it read; a read one does not', async () => {
  ready([item(1), item(2, { read: true })])
  renderPage()
  const [unread, read] = screen.getAllByRole('link', { name: /respondeu/ })
  expect(unread?.getAttribute('href')).toBe('/posts/p1')
  expect(read?.getAttribute('href')).toBe('/posts/p2')
  await userEvent.click(read as HTMLElement)
  expect(screenState.read).not.toHaveBeenCalled()
  await userEvent.click(unread as HTMLElement)
  expect(screenState.read).toHaveBeenCalledWith('n1')
})

test('criterion 17 - a failed next page keeps the cards, shows "Carregar mais" and a toast when it fails again', async () => {
  const fetchNextPage = vi.fn().mockResolvedValue({ isError: true, error: new Error('boom') })
  ready([item(1)], { hasNextPage: true, isFetchNextPageError: true, fetchNextPage })
  renderPage()
  expect(screen.getByText('Texto 1')).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Carregar mais' }))
  expect(fetchNextPage).toHaveBeenCalledTimes(1)
  expect(screenState.error).toHaveBeenCalledWith('Sem conexão com o servidor.')
})

test('criterion 22 - the tab "Não lidas (N)" asks for the unread ones and "Todas" brings the full list back', async () => {
  ready([item(1)])
  renderPage()
  expect(screenState.tabs.at(-1)).toBe('ALL')
  expect(screen.getByRole('button', { name: 'Todas' }).getAttribute('aria-pressed')).toBe('true')
  await userEvent.click(screen.getByRole('button', { name: 'Não lidas (3)' }))
  expect(screenState.tabs.at(-1)).toBe('UNREAD')
  expect(screen.getByRole('button', { name: 'Não lidas (3)' }).getAttribute('aria-pressed')).toBe('true')
  await userEvent.click(screen.getByRole('button', { name: 'Todas' }))
  expect(screenState.tabs.at(-1)).toBe('ALL')
})

test('criterion 23 - "Marcar todas" asks the API to mark every one read', async () => {
  ready([item(1)])
  renderPage()
  await userEvent.click(screen.getByRole('button', { name: /Marcar\s*todas/ }))
  expect(screenState.readAll).toHaveBeenCalledTimes(1)
})

test('criterion 24 - "Marcar todas" is disabled while nothing is unread', () => {
  screenState.count = 0
  ready([item(1, { read: true })])
  renderPage()
  const markAll = screen.getByRole('button', { name: /Marcar\s*todas/ }) as HTMLButtonElement
  expect(markAll.disabled).toBe(true)
  expect(markAll.className).toContain('disabled:opacity-50')
  expect(screen.getByRole('button', { name: 'Não lidas (0)' })).toBeTruthy()
})

test('criterion 25 - the tab "Não lidas" with no item says "Tudo em dia"', async () => {
  ready([])
  renderPage()
  await userEvent.click(screen.getByRole('button', { name: 'Não lidas (3)' }))
  expect(screen.getByText('Tudo em dia')).toBeTruthy()
  expect(screen.getByText('Nenhuma notificação não lida.')).toBeTruthy()
})
