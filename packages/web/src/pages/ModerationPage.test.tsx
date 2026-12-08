import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ModerationPage } from './ModerationPage'

function reportCase(n: number, extra: Record<string, unknown> = {}) {
  return {
    id: `r${n}`,
    targetType: 'POST',
    targetId: `p${n}`,
    postId: `p${n}`,
    targetStatus: 'ACTIVE',
    preview: `Texto ${n}`,
    reportCount: 3,
    reasons: { SPAM: 1, OFFENSIVE: 2 },
    firstReportedAt: new Date(Date.now() - 60 * 60_000).toISOString(),
    lastReportedAt: new Date(Date.now() - 12 * 60_000).toISOString(),
    status: 'OPEN',
    resolution: null,
    resolvedAt: null,
    ...extra,
  }
}

const queue = vi.hoisted(() => ({ state: {} as Record<string, unknown>, calls: [] as unknown[] }))
vi.mock('@/features/moderation/reportQueue', () => ({
  useReportQueue: (status: unknown) => {
    queue.calls.push(status)
    return queue.state
  },
}))

function ready(items: unknown[]) {
  queue.state = {
    data: { pages: [{ items, nextCursor: null }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }
}

beforeEach(() => {
  queue.calls = []
})

function renderPage() {
  render(
    <MemoryRouter>
      <ModerationPage />
    </MemoryRouter>,
  )
}

test('criterion 3 - the screen asks for the open cases and shows them in the order the API answers', () => {
  ready([reportCase(1), reportCase(2)])
  renderPage()
  expect(queue.calls.at(-1)).toBe('OPEN')
  expect(screen.getByRole('heading', { name: 'Moderação' })).toBeTruthy()
  expect(screen.getByRole('link', { name: 'Voltar ao perfil' }).getAttribute('href')).toBe('/profile')
  const cards = screen.getAllByRole('article')
  expect(cards.map((card) => within(card).getByText(/Texto/).textContent)).toEqual(['Texto 1', 'Texto 2'])
})

test('criterion 4 - a case shows its band, preview, reason chips and the time of the last report', () => {
  ready([reportCase(1)])
  renderPage()
  const card = screen.getByRole('article')
  expect(within(card).getByText('Post · 3 denúncia(s)')).toBeTruthy()
  expect(within(card).getByText('Texto 1')).toBeTruthy()
  expect(within(card).getByText('Ofensivo ×2')).toBeTruthy()
  expect(within(card).getByText('Spam ×1')).toBeTruthy()
  expect(within(card).getByText('última denúncia há 12 min')).toBeTruthy()
})

test('criterion 5 - "Ver" opens the post of the case, for a post and for a comment', () => {
  ready([reportCase(1), reportCase(2, { targetType: 'COMMENT', targetId: 'c9', postId: 'p-of-c9' })])
  renderPage()
  const links = screen.getAllByRole('link', { name: 'Ver' })
  expect(links.map((link) => link.getAttribute('href'))).toEqual(['/posts/p1', '/posts/p-of-c9'])
})

test('criterion 7 - content that is gone is "já removido", with the sentence in place of the preview', () => {
  ready([reportCase(1, { targetStatus: 'REMOVED_BY_MODERATOR', preview: null })])
  renderPage()
  const card = screen.getByRole('article')
  expect(within(card).getByText('já removido')).toBeTruthy()
  expect(within(card).getByText('Conteúdo removido pela moderação.')).toBeTruthy()
})
