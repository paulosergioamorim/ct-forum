import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { NuqsTestingAdapter, type OnUrlUpdateFunction } from 'nuqs/adapters/testing'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { Feed } from './Feed'

const categories = [
  { id: 'c1', slug: 'calculo', name: 'Cálculo', description: '', allowedCourseIds: [] },
  { id: 'c2', slug: 'cantina', name: 'Cantina', description: '', allowedCourseIds: [] },
]

function post(n: number, extra: Record<string, unknown> = {}) {
  return {
    id: `p${n}`,
    categoryId: 'c1',
    title: `Título ${n}`,
    author: { id: 'u1', nickname: 'marina_s' },
    score: 23,
    myVote: 0,
    status: 'ACTIVE',
    createdAt: new Date(Date.now() - 12 * 60_000).toISOString(),
    editedAt: null,
    commentCount: 6,
    attachmentCount: 0,
    preview: 'Perdi as duas últimas aulas.',
    ...extra,
  }
}

const feed = vi.hoisted(() => ({
  state: {} as Record<string, unknown>,
  calls: [] as unknown[],
  fetchNextPage: vi.fn(),
}))
vi.mock('@/features/feed/feed', () => ({
  useFeed: (choice: unknown) => {
    feed.calls.push(choice)
    return feed.state
  },
}))
// the vote is the subject of VoteBox.test.tsx; here it only needs to exist
vi.mock('@/features/votes/votes', () => ({
  useVote: () => ({ pending: false, put: vi.fn(), remove: vi.fn(), reload: vi.fn() }),
}))
vi.mock('@/api/generated/hooks/useListCategories', () => ({
  useListCategories: () => ({ data: categories }),
}))

function ready(
  pages: { items: unknown[]; nextCursor: string | null }[],
  extra: Record<string, unknown> = {},
) {
  feed.state = {
    data: { pages },
    error: null,
    isPending: false,
    refetch: vi.fn(),
    hasNextPage: pages.at(-1)?.nextCursor != null,
    isFetchingNextPage: false,
    isFetchNextPageError: false,
    fetchNextPage: feed.fetchNextPage,
    ...extra,
  }
}

// The one observer the page creates; a test makes it report the sentinel as visible.
let observe: { callback: (entries: { isIntersecting: boolean }[]) => void; root: unknown }[] = []
class FakeObserver {
  constructor(callback: (entries: { isIntersecting: boolean }[]) => void, options: { root?: unknown }) {
    observe.push({ callback, root: options.root })
  }
  observe() {}
  disconnect() {}
}

beforeEach(() => {
  feed.calls = []
  feed.fetchNextPage.mockReset()
  observe = []
  vi.stubGlobal('IntersectionObserver', FakeObserver)
})

function renderFeed(search = '') {
  const updates: Parameters<OnUrlUpdateFunction>[0][] = []
  render(
    <NuqsTestingAdapter hasMemory searchParams={search} onUrlUpdate={(event) => updates.push(event)}>
      <MemoryRouter>
        <Feed />
      </MemoryRouter>
    </NuqsTestingAdapter>,
  )
  return updates
}

test('criterion 4 - a card shows author, age, category, title, preview, score, comments and the attachment mark', () => {
  ready([{ items: [post(1, { attachmentCount: 2 })], nextCursor: null }])
  renderFeed()
  expect(screen.getByText('@marina_s')).toBeTruthy()
  expect(screen.getByText('há 12 min')).toBeTruthy()
  expect(screen.getAllByText('Cálculo').length).toBe(2) // the chip and the card's tag
  expect(screen.getByRole('heading', { name: 'Título 1' })).toBeTruthy()
  expect(screen.getByText('Perdi as duas últimas aulas.')).toBeTruthy()
  expect(screen.getByText('2 anexos')).toBeTruthy()
  expect(screen.getByRole('link', { name: '6 comentários' })).toBeTruthy()
})

test('criterion 4 - "Todas", one chip per category and the three tabs are there, "Todas" and "Novos" pressed', () => {
  ready([{ items: [post(1)], nextCursor: null }])
  renderFeed()
  expect(screen.getByRole('button', { name: 'Todas' }).getAttribute('aria-pressed')).toBe('true')
  expect(screen.getByRole('button', { name: 'Cantina' }).getAttribute('aria-pressed')).toBe('false')
  expect(screen.getByRole('button', { name: 'Novos' }).getAttribute('aria-pressed')).toBe('true')
  expect(screen.getByRole('button', { name: 'Em alta' })).toBeTruthy()
})

test('criterion 4 - a post with no attachment shows no mark, and an erased author reads @usuário removido', () => {
  ready([{ items: [post(1, { author: null })], nextCursor: null }])
  renderFeed()
  expect(screen.queryByText(/anexo/)).toBeNull()
  expect(screen.getByText('@usuário removido')).toBeTruthy()
})

test('criterion 5 - a category chip and a tab write ?cat and ?sort, "Todas" and "Novos" write nothing', async () => {
  ready([{ items: [post(1)], nextCursor: null }])
  const updates = renderFeed()
  await userEvent.click(screen.getByRole('button', { name: 'Cantina' }))
  expect(updates.at(-1)?.queryString).toBe('?cat=cantina')
  await userEvent.click(screen.getByRole('button', { name: 'Top' }))
  expect(updates.at(-1)?.queryString).toBe('?cat=cantina&sort=top')
  await userEvent.click(screen.getByRole('button', { name: 'Todas' }))
  expect(updates.at(-1)?.queryString).toBe('?sort=top')
  await userEvent.click(screen.getByRole('button', { name: 'Novos' }))
  expect(updates.at(-1)?.queryString).toBe('')
})

test('criterion 5 - the URL selects the chip and the tab, and the list asks for that choice', () => {
  ready([{ items: [post(1)], nextCursor: null }])
  renderFeed('?cat=cantina&sort=top')
  expect(screen.getByRole('button', { name: 'Cantina' }).getAttribute('aria-pressed')).toBe('true')
  expect(screen.getByRole('button', { name: 'Top' }).getAttribute('aria-pressed')).toBe('true')
  expect(feed.calls.at(-1)).toEqual({ categoryId: 'c2', sort: 'top' })
})

test('criterion 5 - an unknown ?cat is "Todas", with no error', () => {
  ready([{ items: [post(1)], nextCursor: null }])
  renderFeed('?cat=nao-existe')
  expect(screen.getByRole('button', { name: 'Todas' }).getAttribute('aria-pressed')).toBe('true')
  expect(feed.calls.at(-1)).toEqual({ categoryId: undefined, sort: 'new' })
})

test('criterion 6 - when the sentinel is near and there is a next cursor, one more page is asked', () => {
  ready([{ items: [post(1)], nextCursor: 'c' }])
  renderFeed()
  expect(observe.length).toBeGreaterThan(0)
  observe.at(-1)?.callback([{ isIntersecting: true }])
  expect(feed.fetchNextPage).toHaveBeenCalledOnce()
})

test('criterion 6 - while a page loads nothing more is asked and "Carregando…" follows the last card', () => {
  ready([{ items: [post(1)], nextCursor: 'c' }], { isFetchingNextPage: true })
  renderFeed()
  observe.at(-1)?.callback([{ isIntersecting: true }])
  expect(feed.fetchNextPage).not.toHaveBeenCalled()
  expect(screen.getByText('Carregando…')).toBeTruthy()
})

test('criterion 6 - with no next cursor there is no sentinel, no request and no "Carregando…"', () => {
  ready([{ items: [post(1)], nextCursor: null }])
  renderFeed()
  expect(observe.length).toBe(0)
  expect(screen.queryByText('Carregando…')).toBeNull()
})

test('criterion 6 - pages are appended in order, one card per post', () => {
  ready([
    { items: [post(1), post(2)], nextCursor: 'c' },
    { items: [post(3)], nextCursor: null },
  ])
  renderFeed()
  expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual([
    'Título 1',
    'Título 2',
    'Título 3',
  ])
})

test('criterion 6 - the sentinel watches the scroll container, not the window', () => {
  ready([{ items: [post(1)], nextCursor: 'c' }])
  const wrapper = document.createElement('div')
  wrapper.setAttribute('data-scroll-root', '')
  document.body.append(wrapper)
  render(
    <NuqsTestingAdapter>
      <MemoryRouter>
        <Feed />
      </MemoryRouter>
    </NuqsTestingAdapter>,
    { container: wrapper },
  )
  expect(observe.at(-1)?.root).toBe(wrapper)
})

test('criterion 7 - an empty list says "Nada por aqui." and "Comece a conversa."', () => {
  ready([{ items: [], nextCursor: null }])
  renderFeed()
  expect(screen.getByText(/Nada por aqui\./).textContent).toContain('Comece a conversa.')
})

test('criterion 7 - while the first page loads it says "Carregando…"', () => {
  feed.state = { data: undefined, error: null, isPending: true, refetch: vi.fn() }
  renderFeed()
  expect(screen.getByText('Carregando…')).toBeTruthy()
})

test('criterion 7 - a failure shows the error and a button that repeats the request', async () => {
  const refetch = vi.fn()
  feed.state = { data: undefined, error: new TypeError('Failed to fetch'), isPending: false, refetch }
  renderFeed()
  await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
  expect(refetch).toHaveBeenCalledOnce()
})

test('criterion 8 - the title and the comment button open the post', () => {
  ready([{ items: [post(7)], nextCursor: null }])
  renderFeed()
  expect(screen.getByRole('link', { name: /Título 7/ }).getAttribute('href')).toBe('/posts/p7')
  expect(screen.getByRole('link', { name: '6 comentários' }).getAttribute('href')).toBe('/posts/p7')
})

test('web-redesign 20 - a failed next page keeps the posts and offers to try it again', async () => {
  ready([{ items: [post(1), post(2)], nextCursor: 'n' }], {
    error: new Error('500'),
    isFetchNextPageError: true,
  })
  renderFeed()
  expect(screen.getAllByRole('article')).toHaveLength(2)
  expect(screen.getByText('Não foi possível carregar mais posts.')).toBeTruthy()
  feed.fetchNextPage.mockClear()
  await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
  expect(feed.fetchNextPage).toHaveBeenCalledOnce()
})
