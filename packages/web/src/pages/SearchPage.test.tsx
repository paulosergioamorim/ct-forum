import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { NuqsTestingAdapter, type OnUrlUpdateFunction } from 'nuqs/adapters/testing'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { SearchPage } from './SearchPage'

const categories = [
  { id: 'c1', slug: 'calculo', name: 'Cálculo', description: '', allowedCourseIds: [] },
  { id: 'c2', slug: 'cantina', name: 'Cantina', description: '', allowedCourseIds: [] },
]

function hit(n: number, extra: Record<string, unknown> = {}) {
  return {
    id: `p${n}`,
    title: `Título ${n}`,
    categoryId: 'c1',
    author: { id: 'u1', nickname: 'marina_s' },
    score: 23,
    createdAt: new Date(Date.now() - 12 * 60_000).toISOString(),
    ...extra,
  }
}

const search = vi.hoisted(() => ({ state: {} as Record<string, unknown>, calls: [] as unknown[] }))
vi.mock('@/features/search/search', () => ({
  useSearch: (choice: unknown) => {
    search.calls.push(choice)
    return search.state
  },
}))
vi.mock('@/api/generated/hooks/useListCategories', () => ({
  useListCategories: () => ({ data: categories }),
}))

function ready(items: unknown[], nextCursor: string | null = null) {
  search.state = {
    data: { pages: [{ items, nextCursor }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }
}

beforeEach(() => {
  search.calls = []
  search.state = {}
})

function renderSearch(query = '') {
  const updates: Parameters<OnUrlUpdateFunction>[0][] = []
  render(
    <NuqsTestingAdapter hasMemory searchParams={query} onUrlUpdate={(event) => updates.push(event)}>
      <MemoryRouter>
        <SearchPage />
      </MemoryRouter>
    </NuqsTestingAdapter>,
  )
  return updates
}

test('criterion 1 - with no q the screen asks what you look for and calls nothing', () => {
  renderSearch()
  expect(screen.getByText('O que você procura?')).toBeTruthy()
  expect(
    screen.getByText(
      'Busque em títulos e textos de posts publicados. Posts apagados ou removidos não aparecem.',
    ),
  ).toBeTruthy()
  expect(search.calls).toEqual([])
})

test('criterion 2 - typing writes nothing; Enter writes the trimmed text to ?q', async () => {
  const updates = renderSearch()
  await userEvent.type(screen.getByRole('searchbox', { name: 'Buscar posts' }), '  cálculo ')
  expect(updates).toEqual([])
  await userEvent.keyboard('{Enter}')
  expect(updates.at(-1)?.queryString).toBe('?q=cálculo')
})

test('criterion 3 - the URL fills the field and asks for the trimmed q, with "mais relevantes primeiro"', () => {
  ready([hit(1)])
  renderSearch('?q=cálculo')
  expect((screen.getByRole('searchbox') as HTMLInputElement).value).toBe('cálculo')
  expect(search.calls.at(-1)).toEqual({ q: 'cálculo' })
  expect(screen.getByText('mais relevantes primeiro')).toBeTruthy()
  expect(screen.queryByText(/resultado/)).toBeNull()
})

test('criterion 4 - a card shows category, author, age, title and score, and nothing else', () => {
  ready([hit(1)])
  renderSearch('?q=cálculo')
  expect(screen.getAllByText('Cálculo').length).toBe(2) // the chip and the card's tag
  expect(screen.getByText(/@marina_s · há 12 min/)).toBeTruthy()
  expect(screen.getByRole('heading', { name: 'Título 1' })).toBeTruthy()
  expect(screen.getByText('23')).toBeTruthy()
  expect(screen.queryByText(/comentário/)).toBeNull()
  expect(screen.queryByRole('button', { name: /voto/i })).toBeNull()
})

test('criterion 4 - an erased author reads @usuário removido and an unknown category has no name', () => {
  ready([hit(1, { author: null, categoryId: 'unknown' })])
  renderSearch('?q=cálculo')
  expect(screen.getByText(/@usuário removido/)).toBeTruthy()
  expect(screen.getAllByText('Cálculo').length).toBe(1) // the chip only
})

test('criterion 5 - a card links to the post', () => {
  ready([hit(7)])
  renderSearch('?q=cálculo')
  expect(screen.getByRole('link', { name: /Título 7/ }).getAttribute('href')).toBe('/posts/p7')
})

test('criterion 6 - one character, spaced or not, shows the sentence and calls nothing', () => {
  renderSearch('?q=%20a%20')
  expect(screen.getByText('Mais uma letra')).toBeTruthy()
  expect(screen.getByText('A busca precisa de 2 a 100 caracteres.')).toBeTruthy()
  expect(search.calls).toEqual([])
})

test('criterion 6 - a hundred and one characters in the URL show the same sentence and call nothing', () => {
  renderSearch(`?q=${'a'.repeat(101)}`)
  expect(screen.getByText('A busca precisa de 2 a 100 caracteres.')).toBeTruthy()
  expect(search.calls).toEqual([])
})

test('criterion 7 - submitting only spaces removes q from the URL', async () => {
  const updates = renderSearch('?q=cálculo')
  search.state = { data: { pages: [{ items: [], nextCursor: null }] }, error: null, isPending: false }
  const field = screen.getByRole('searchbox')
  await userEvent.clear(field)
  await userEvent.type(field, '   {Enter}')
  expect(updates.at(-1)?.queryString).toBe('')
})

test('criterion 8 - no items shows "Nada encontrado" and the text searched', () => {
  ready([])
  renderSearch('?q=xyzzy')
  expect(screen.getByText(/Nada encontrado/)).toBeTruthy()
  expect(screen.getByText(/Nenhum post para “xyzzy”\./)).toBeTruthy()
})

test('criterion 22 - the back arrow leads to the feed', () => {
  renderSearch()
  expect(screen.getByRole('link', { name: 'Voltar ao feed' }).getAttribute('href')).toBe('/')
})

test('criterion 11 - "Todas" and one chip per category are there, "Todas" pressed with no cat', () => {
  ready([hit(1)])
  renderSearch('?q=cálculo')
  expect(screen.getByRole('button', { name: 'Todas' }).getAttribute('aria-pressed')).toBe('true')
  expect(screen.getByRole('button', { name: 'Cálculo' }).getAttribute('aria-pressed')).toBe('false')
  expect(screen.getByRole('button', { name: 'Cantina' })).toBeTruthy()
})

test('criterion 12 - a chip writes its slug to ?cat and keeps q, "Todas" removes it', async () => {
  ready([hit(1)])
  const updates = renderSearch('?q=cálculo')
  await userEvent.click(screen.getByRole('button', { name: 'Cantina' }))
  expect(updates.at(-1)?.queryString).toBe('?q=cálculo&cat=cantina')
  await userEvent.click(screen.getByRole('button', { name: 'Todas' }))
  expect(updates.at(-1)?.queryString).toBe('?q=cálculo')
})

test('criterion 12 - the URL presses the chip and the search asks for that category id', () => {
  ready([hit(1)])
  renderSearch('?q=cálculo&cat=calculo')
  expect(screen.getByRole('button', { name: 'Cálculo' }).getAttribute('aria-pressed')).toBe('true')
  expect(search.calls.at(-1)).toEqual({ q: 'cálculo', categoryId: 'c1' })
})

test('criterion 13 - a slug no category has is "Todas", with no error', () => {
  ready([hit(1)])
  renderSearch('?q=cálculo&cat=nao-existe')
  expect(screen.getByRole('button', { name: 'Todas' }).getAttribute('aria-pressed')).toBe('true')
  expect(search.calls.at(-1)).toEqual({ q: 'cálculo', categoryId: undefined })
  expect(screen.queryByRole('alert')).toBeNull()
})

test('criterion 14 - a chip with no q or one character keeps the sentence and is pressed', async () => {
  renderSearch('?q=a&cat=cantina')
  expect(screen.getByText('A busca precisa de 2 a 100 caracteres.')).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Cantina' }).getAttribute('aria-pressed')).toBe('true')
  expect(search.calls).toEqual([])
})

test('criterion 8 - with a category chosen the empty state names it and suggests another', () => {
  ready([])
  renderSearch('?q=xyzzy&cat=cantina')
  expect(screen.getByText(/Nenhum post para “xyzzy” em Cantina\. Tente outra categoria\./)).toBeTruthy()
})
