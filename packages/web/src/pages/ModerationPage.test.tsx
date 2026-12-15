import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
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

// resolving a case is the subject of CaseCard.test.tsx and resolveCase.test.tsx; here the cards only need to exist
vi.mock('@/features/moderation/resolveCase', () => ({
  useResolveCase: () => ({ pending: false, dismiss: vi.fn(), removeContent: vi.fn() }),
}))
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

test('criterion 9 - "Resolvidas" asks for the resolved cases, with the outcome badge and no action but "Ver"', async () => {
  ready([reportCase(1)])
  renderPage()
  await userEvent.click(screen.getByRole('button', { name: 'Resolvidas' }))
  expect(queue.calls.at(-1)).toBe('RESOLVED')
  ready([
    reportCase(1, {
      status: 'RESOLVED',
      resolution: 'ACTIONED',
      resolvedAt: new Date(Date.now() - 2 * 60 * 60_000).toISOString(),
    }),
    reportCase(2, {
      status: 'RESOLVED',
      resolution: 'DISMISSED',
      resolvedAt: new Date(Date.now() - 2 * 60 * 60_000).toISOString(),
    }),
  ])
  await userEvent.click(screen.getByRole('button', { name: 'Abertas' }))
  await userEvent.click(screen.getByRole('button', { name: 'Resolvidas' }))
  expect(screen.getByText('conteúdo removido')).toBeTruthy()
  expect(screen.getByText('dispensada')).toBeTruthy()
  expect(screen.getAllByText(/resolvida há/).length).toBe(2)
  expect(screen.queryByRole('button', { name: 'Dispensar' })).toBeNull()
})

test('criterion 3 - the tab "Abertas" starts selected', () => {
  ready([])
  renderPage()
  expect(screen.getByRole('button', { name: 'Abertas' }).getAttribute('aria-pressed')).toBe('true')
  expect(screen.getByRole('button', { name: 'Resolvidas' }).getAttribute('aria-pressed')).toBe('false')
})

test('criteria 10 and 11 - an empty tab says so', async () => {
  ready([])
  renderPage()
  expect(screen.getByText('Fila vazia')).toBeTruthy()
  expect(screen.getByText('Nenhuma denúncia aberta. Bom trabalho.')).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Resolvidas' }))
  expect(screen.getByText('Nada resolvido ainda')).toBeTruthy()
  expect(screen.getByText('As denúncias resolvidas aparecem aqui.')).toBeTruthy()
})

test('criterion 12 - the order sentence stays under the list', () => {
  ready([reportCase(1)])
  renderPage()
  expect(
    screen.getByText('Ordem: mais denunciados primeiro nas abertas; resolvidos mais recentes primeiro.'),
  ).toBeTruthy()
})

test('criterion 13 - a failed first page shows the detail and "Tentar novamente" asks again', async () => {
  const refetch = vi.fn()
  queue.state = { data: undefined, error: new Error('boom'), isPending: false, refetch }
  renderPage()
  expect(screen.getByRole('alert').textContent).toContain('Sem conexão com o servidor.')
  await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
  expect(refetch).toHaveBeenCalledTimes(1)
})

let observers: { callback: (entries: { isIntersecting: boolean }[]) => void }[] = []
class FakeObserver {
  constructor(callback: (entries: { isIntersecting: boolean }[]) => void) {
    observers.push({ callback })
  }
  observe() {}
  disconnect() {}
}

function more(extra: Record<string, unknown>) {
  const fetchNextPage = vi.fn()
  ready([reportCase(1)])
  queue.state = {
    ...queue.state,
    hasNextPage: true,
    isFetchingNextPage: false,
    isFetchNextPageError: false,
    fetchNextPage,
    ...extra,
  }
  return fetchNextPage
}

test('criterion 14 - near the end of a list with a next page it asks for it, and shows no "Carregar mais"', () => {
  vi.stubGlobal('IntersectionObserver', FakeObserver)
  observers = []
  const fetchNextPage = more({})
  renderPage()
  expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull()
  observers.at(-1)?.callback([{ isIntersecting: true }])
  expect(fetchNextPage).toHaveBeenCalledTimes(1)
})

test('criterion 14 - with no next page nothing is asked', () => {
  vi.stubGlobal('IntersectionObserver', FakeObserver)
  observers = []
  const fetchNextPage = more({ hasNextPage: false })
  renderPage()
  expect(observers).toEqual([])
  expect(fetchNextPage).not.toHaveBeenCalled()
})

test('criterion 15 - a later page that answers 429 keeps the cases and says in how many seconds to try again', () => {
  vi.stubGlobal('IntersectionObserver', FakeObserver)
  const error = new ResponseError({
    data: { status: 429, title: 't', code: 'rate_limited', detail: 'd' },
    status: 429,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers({ 'Retry-After': '30' }),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
  more({ isFetchNextPageError: true, error })
  renderPage()
  expect(screen.getByText('Texto 1')).toBeTruthy()
  expect(screen.getByRole('alert').textContent).toContain('Muitas consultas. Tente de novo em 30 segundos.')
})

test('criterion 16 - changing the tab closes the open reason form', async () => {
  ready([reportCase(1)])
  renderPage()
  await userEvent.click(screen.getByRole('button', { name: 'Remover conteúdo' }))
  expect(screen.getByRole('textbox', { name: 'Motivo da remoção' })).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Resolvidas' }))
  await userEvent.click(screen.getByRole('button', { name: 'Abertas' }))
  expect(screen.queryByRole('textbox')).toBeNull()
})

test('criterion 18 - only one card has the reason form open', async () => {
  ready([reportCase(1), reportCase(2)])
  renderPage()
  const [first, second] = screen.getAllByRole('button', { name: 'Remover conteúdo' })
  await userEvent.click(first as HTMLElement)
  await userEvent.click(second as HTMLElement)
  expect(screen.getAllByRole('textbox', { name: 'Motivo da remoção' })).toHaveLength(1)
})

test('web-redesign 29 - the last case fades out while the empty state comes in', async () => {
  ready([reportCase(1)])
  const page = () => (
    <MemoryRouter>
      <ModerationPage />
    </MemoryRouter>
  )
  const { rerender } = render(page())
  ready([])
  rerender(page())
  expect(screen.getByRole('article')).toBeTruthy()
  expect(screen.getByRole('status')).toBeTruthy()
  await waitFor(() => expect(screen.queryByRole('article')).toBeNull())
})
