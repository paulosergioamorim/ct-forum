import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '../api/client'
import { NewPostPage } from './NewPostPage'

const categories = [
  { id: 'c1', slug: 'calculo', name: 'Cálculo', description: '', allowedCourseIds: [] },
  { id: 'c2', slug: 'cantina', name: 'Cantina', description: '', allowedCourseIds: ['k1'] },
]
const mocks = vi.hoisted(() => ({
  me: { roles: ['STUDENT'], courseId: 'k2' } as Record<string, unknown>,
  mutate: vi.fn(),
  pending: false,
}))
vi.mock('../api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: mocks.me }) }))
vi.mock('../api/generated/hooks/useListCategories', () => ({
  useListCategories: () => ({ data: categories, error: null, isPending: false, refetch: vi.fn() }),
}))
vi.mock('../api/generated/hooks/useCreatePost', () => ({
  useCreatePost: () => ({ mutate: mocks.mutate, isPending: mocks.pending }),
}))

function renderNew() {
  const router = createMemoryRouter(
    [
      { path: '/new', element: <NewPostPage /> },
      { path: '/', element: <p>feed</p> },
      { path: '/posts/:id', element: <p>post</p> },
    ],
    { initialEntries: ['/new'] },
  )
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

beforeEach(() => {
  mocks.me = { roles: ['STUDENT'], courseId: 'k2' }
  mocks.pending = false
  mocks.mutate.mockReset()
  // jsdom has no modal dialog
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
})

test('criteria 1, 2 - the form shows the chips and only the chosen one is pressed', async () => {
  const user = userEvent.setup()
  renderNew()
  expect(screen.getByLabelText('2. Título')).toBeTruthy()
  const chip = screen.getByRole('button', { name: 'Cálculo' })
  expect(chip.getAttribute('aria-pressed')).toBe('false')
  await user.click(chip)
  expect(chip.getAttribute('aria-pressed')).toBe('true')
})

test('criterion 3 - the counters follow the title and the text', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.type(screen.getByLabelText('2. Título'), 'abcd')
  await user.type(screen.getByLabelText(/3\. Texto/), 'xy')
  expect(screen.getByText('4/150')).toBeTruthy()
  expect(screen.getByText('2/10000')).toBeTruthy()
})

test('criterion 12 - a category closed to the course of the student is disabled', () => {
  renderNew()
  expect((screen.getByRole('button', { name: 'Cantina' }) as HTMLButtonElement).disabled).toBe(true)
  expect((screen.getByRole('button', { name: 'Cálculo' }) as HTMLButtonElement).disabled).toBe(false)
})

test('criterion 5 - publishing an empty form sends nothing and shows both sentences', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(mocks.mutate).not.toHaveBeenCalled()
  expect(screen.getByText('Escolha uma categoria.')).toBeTruthy()
  expect(screen.getByText('O título precisa de 3 a 150 caracteres.')).toBeTruthy()
})

test('criteria 4, 7, 8 - publishing sends the trimmed title, shows the card and opens the post', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  const router = renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), '  Meu post ')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(mocks.mutate.mock.calls[0]?.[0]).toEqual({
    path: { categoryId: 'c1' },
    body: { title: 'Meu post' },
  })
  const card = screen.getByRole('status')
  expect(within(card).getByText('Publicado')).toBeTruthy()
  expect(within(card).getByText('em Cálculo · 0 anexo(s)')).toBeTruthy()
  await user.click(screen.getByRole('link', { name: 'Ver o post' }))
  expect(router.state.location.pathname).toBe('/posts/p9')
})

test('criterion 8 - "Escrever outro" shows the empty form', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  await user.click(screen.getByRole('button', { name: 'Escrever outro' }))
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('')
})

test('criterion 9 - a 429 shows its sentence and keeps what was typed', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) =>
    callbacks.onError(
      new ResponseError({
        data: { status: 429, title: 't', code: 'rate_limited', detail: 'd' },
        status: 429,
        statusText: 'x',
        contentType: 'application/problem+json',
        headers: new Headers(),
        request: new Request('http://localhost/x'),
        response: new Response(),
      } as never),
    ),
  )
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(screen.getByText('Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos.')).toBeTruthy()
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('Meu post')
})

test('criterion 11 - "Publicar" is disabled while createPost is in flight', () => {
  mocks.pending = true
  renderNew()
  expect((screen.getByRole('button', { name: 'Publicar' }) as HTMLButtonElement).disabled).toBe(true)
})

test('criterion 13 - an empty form closes at once, a filled one asks first', async () => {
  const user = userEvent.setup()
  const router = renderNew()
  await user.type(screen.getByLabelText('2. Título'), 'abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(router.state.location.pathname).toBe('/new')
  const dialog = screen.getByRole('dialog', { name: 'Descartar este post?' })
  await user.click(within(dialog).getByRole('button', { name: 'Voltar' }))
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  await user.click(screen.getByRole('button', { name: 'Descartar' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
})

test('criterion 13 - the close button of an empty form opens the feed', async () => {
  const user = userEvent.setup()
  const router = renderNew()
  await user.click(screen.getByRole('button', { name: 'Fechar e voltar ao feed' }))
  expect(router.state.location.pathname).toBe('/')
})

test('criterion 13 - Escape closes the dialog and keeps the form', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.type(screen.getByLabelText('2. Título'), 'abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  fireEvent(screen.getByRole('dialog'), new Event('close'))
  expect(screen.queryByRole('dialog')).toBeNull()
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('abc')
})
