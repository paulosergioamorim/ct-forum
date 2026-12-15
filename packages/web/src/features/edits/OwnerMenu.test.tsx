import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import type { CommentResponse } from '@/api/generated/types/CommentResponse'
import { CommentItem } from '@/features/comments'
import { PostEditor } from './Editors'
import { OwnerMenu } from './OwnerMenu'

const calls = vi.hoisted(() => ({
  updatePost: vi.fn(),
  updateComment: vi.fn(),
  deletePost: vi.fn(),
  deleteComment: vi.fn(),
}))

vi.mock('@/api/generated/hooks/useUpdatePost', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useUpdatePost: (o: never) =>
      useMutation({ mutationFn: calls.updatePost, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useUpdateComment', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useUpdateComment: (o: never) =>
      useMutation({ mutationFn: calls.updateComment, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useDeletePost', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useDeletePost: (o: never) =>
      useMutation({ mutationFn: calls.deletePost, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useDeleteComment', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useDeleteComment: (o: never) =>
      useMutation({ mutationFn: calls.deleteComment, ...(o as { mutation: object }).mutation }),
  }
})
// the vote is not the subject here
vi.mock('@/features/votes/votes', () => ({
  useVote: () => ({ pending: false, put: vi.fn(), remove: vi.fn(), reload: vi.fn() }),
}))

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts, carryToastsInto: () => () => {} }))

const COMMENTS_KEY = [{ url: '/api/v1/posts/comments' }, 'p1']
const FEED_KEY = [{ url: '/api/v1/posts' }, 'feed', null, 'new']

let client: QueryClient
beforeEach(() => {
  for (const mock of [...Object.values(calls), ...Object.values(toasts)]) mock.mockReset()
  // jsdom has no modal dialog; Escape in a browser closes it and fires `close`, which the test does by hand.
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})

function problem(status: number, code: string, detail = 'd') {
  return new ResponseError({
    data: { status, title: 'x', code, detail },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

const mine: CommentResponse = {
  id: 'c1',
  postId: 'p1',
  parentId: null,
  depth: 1,
  body: 'meu texto',
  author: { id: 'u-me', nickname: 'eu' },
  score: 1,
  myVote: 0,
  status: 'ACTIVE',
  createdAt: new Date().toISOString(),
  editedAt: null,
  replies: [],
} as CommentResponse

function wrap(ui: React.ReactNode) {
  return (
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/posts/p1']}>
        <Routes>
          <Route path="/" element={<p>feed</p>} />
          <Route path="/posts/:id" element={ui} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  )
}

/** A comment of the cached tree, drawn from the cache so that a cache update shows. */
function renderComment(extra: Partial<CommentResponse> = {}, viewerId = 'u-me') {
  const item = { ...mine, ...extra }
  client.setQueryData(COMMENTS_KEY, { pages: [{ items: [item], nextCursor: null }], pageParams: [undefined] })
  return render(wrap(<CommentFromCache viewerId={viewerId} />))
}
function CommentFromCache({ viewerId }: { viewerId: string }) {
  const q = useQuery({
    queryKey: COMMENTS_KEY,
    queryFn: () => client.getQueryData(COMMENTS_KEY) as never,
    staleTime: Infinity,
  })
  const items = (q.data as unknown as { pages: { items: CommentResponse[] }[] }).pages[0]?.items ?? []
  return <CommentItem comment={items[0] as CommentResponse} postAuthorId="u-other" viewerId={viewerId} />
}

const menuButton = () => screen.getByRole('button', { name: 'Mais opções do comentário' })

test('criterion 22 - the menu button opens "Editar" and "Apagar" and Escape closes it back to the button', async () => {
  renderComment()
  expect(menuButton().getAttribute('aria-expanded')).toBe('false')
  await userEvent.click(menuButton())
  expect(menuButton().getAttribute('aria-expanded')).toBe('true')
  expect(screen.getByRole('menuitem', { name: 'Editar' })).toBeTruthy()
  expect(screen.getByRole('menuitem', { name: 'Apagar' })).toBeTruthy()
  await userEvent.keyboard('{Escape}')
  expect(document.activeElement).toBe(menuButton())
  await waitFor(() => expect(screen.queryByRole('menu')).toBeNull())
})

test('criterion 22 - a comment of someone else has no menu button', () => {
  renderComment({}, 'u-someone-else')
  expect(screen.queryByRole('button', { name: /Mais opções/ })).toBeNull()
})

test('criterion 22 - a removed comment of the viewer has no menu button', () => {
  renderComment({ status: 'DELETED_BY_AUTHOR', body: null })
  expect(screen.queryByRole('button', { name: /Mais opções/ })).toBeNull()
})

test('criterion 23 - editing a comment saves the body, shows it and "editado"', async () => {
  calls.updateComment.mockResolvedValue({ ...mine, body: 'texto novo', editedAt: new Date().toISOString() })
  renderComment()
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Editar' }))
  const field = screen.getByRole('textbox', { name: 'Editar comentário' }) as HTMLTextAreaElement
  expect(field.value).toBe('meu texto')
  expect((screen.getByRole('button', { name: 'Salvar' }) as HTMLButtonElement).disabled).toBe(true)
  await userEvent.clear(field)
  expect((screen.getByRole('button', { name: 'Salvar' }) as HTMLButtonElement).disabled).toBe(true)
  await userEvent.type(field, 'texto novo')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  expect(calls.updateComment).toHaveBeenCalledWith(
    { path: { id: 'c1' }, body: { body: 'texto novo' } },
    expect.anything(),
  )
  await waitFor(() => expect(screen.getByText('texto novo')).toBeTruthy())
  expect(toasts.success).toHaveBeenCalledWith('Comentário editado')
  expect(screen.getByText(/· editado/)).toBeTruthy()
  expect(screen.queryByRole('textbox')).toBeNull()
})

test('criterion 23 - "Cancelar" discards the edit and sends nothing', async () => {
  renderComment()
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Editar' }))
  await userEvent.type(screen.getByRole('textbox', { name: 'Editar comentário' }), ' extra')
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(calls.updateComment).not.toHaveBeenCalled()
  expect(screen.getByText('meu texto')).toBeTruthy()
})

test('criterion 23 - a comment over 5000 characters shows the limit and sends nothing', async () => {
  renderComment()
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Editar' }))
  const field = screen.getByRole('textbox', { name: 'Editar comentário' })
  await userEvent.clear(field)
  await userEvent.click(field)
  await userEvent.paste('a'.repeat(5001))
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  expect(screen.getByRole('alert').textContent).toBe('No máximo 5000 caracteres.')
  expect(calls.updateComment).not.toHaveBeenCalled()
})

test('criterion 24 - edit_window_closed shows the message and keeps the editor open', async () => {
  calls.updateComment.mockRejectedValue(problem(422, 'edit_window_closed'))
  renderComment()
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Editar' }))
  await userEvent.type(screen.getByRole('textbox', { name: 'Editar comentário' }), '!')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  await waitFor(() =>
    expect(toasts.error).toHaveBeenCalledWith('O prazo de 15 minutos para editar terminou.'),
  )
  expect(screen.queryByRole('alert')).toBeNull()
  expect(screen.getByRole('textbox', { name: 'Editar comentário' })).toBeTruthy()
})

test('criterion 24 - content_removed shows the message and reloads the comments', async () => {
  calls.updateComment.mockRejectedValue(problem(409, 'content_removed'))
  renderComment()
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Editar' }))
  await userEvent.type(screen.getByRole('textbox', { name: 'Editar comentário' }), '!')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith('Este conteúdo foi apagado ou removido.'))
  expect(invalidate).toHaveBeenCalledWith({ queryKey: [{ url: '/api/v1/posts/comments' }] })
})

test('criterion 25 - "Apagar" asks first; "Cancelar" and Escape send nothing', async () => {
  renderComment()
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Apagar' }))
  expect(screen.getByRole('dialog', { name: 'Apagar este comentário?' })).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  await waitFor(() => expect(document.activeElement).toBe(menuButton()))
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Apagar' }))
  fireEvent(screen.getByRole('dialog'), new Event('cancel', { cancelable: true }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  await waitFor(() => expect(document.activeElement).toBe(menuButton()))
  expect(calls.deleteComment).not.toHaveBeenCalled()
})

test('criterion 25 - confirming deletes the comment and shows "[apagado pelo autor]"', async () => {
  calls.deleteComment.mockResolvedValue(undefined)
  renderComment()
  await userEvent.click(menuButton())
  await userEvent.click(screen.getByRole('menuitem', { name: 'Apagar' }))
  await userEvent.click(screen.getByRole('button', { name: 'Apagar' }))
  expect(calls.deleteComment).toHaveBeenCalledWith({ path: { id: 'c1' } }, expect.anything())
  await waitFor(() => expect(screen.getByText('[apagado pelo autor]')).toBeTruthy())
  expect(toasts.success).toHaveBeenCalledWith('Comentário apagado')
  expect(screen.queryByRole('button', { name: /Mais opções/ })).toBeNull()
})

test('criterion 25 - confirming the delete of a post goes to the feed and reloads it', async () => {
  calls.deletePost.mockResolvedValue(undefined)
  client.setQueryData(FEED_KEY, { pages: [{ items: [], nextCursor: null }], pageParams: [undefined] })
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  render(wrap(<OwnerMenu kind="post" id="p1" onEdit={() => {}} />))
  await userEvent.click(screen.getByRole('button', { name: 'Mais opções do post' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Apagar' }))
  expect(screen.getByRole('dialog', { name: 'Apagar este post?' })).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Apagar' }))
  await waitFor(() => expect(screen.getByText('feed')).toBeTruthy())
  expect(toasts.success).toHaveBeenCalledWith('Post apagado')
  expect(calls.deletePost).toHaveBeenCalledWith({ path: { id: 'p1' } }, expect.anything())
  expect(invalidate).toHaveBeenCalledWith({ queryKey: [{ url: '/api/v1/posts' }, 'feed'] })
})

test('criterion 23 - editing a post sends only the changed field and updates the post and the feed caches', async () => {
  const edited = new Date().toISOString()
  calls.updatePost.mockResolvedValue({ id: 'p1', title: 'Um título', body: 'corpo novo', editedAt: edited })
  const postKey = [{ url: '/api/v1/posts/:id', params: { id: 'p1' } }]
  client.setQueryData(postKey, { id: 'p1', title: 'Um título', body: 'corpo', editedAt: null })
  client.setQueryData(FEED_KEY, {
    pages: [{ items: [{ id: 'p1', title: 'Um título', editedAt: null }], nextCursor: null }],
    pageParams: [undefined],
  })
  const done = vi.fn()
  render(wrap(<PostEditor id="p1" title="Um título" body="corpo" onDone={done} />))
  expect((screen.getByRole('button', { name: 'Salvar' }) as HTMLButtonElement).disabled).toBe(true)
  const body = screen.getByLabelText('Texto')
  await userEvent.clear(body)
  await userEvent.type(body, 'corpo novo')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  expect(calls.updatePost).toHaveBeenCalledWith(
    { path: { id: 'p1' }, body: { body: 'corpo novo' } },
    expect.anything(),
  )
  await waitFor(() => expect(done).toHaveBeenCalled())
  expect(client.getQueryData(postKey)).toMatchObject({ body: 'corpo novo', editedAt: edited })
  expect(toasts.success).toHaveBeenCalledWith('Post editado')
  const feed = client.getQueryData(FEED_KEY) as { pages: { items: { editedAt: string }[] }[] }
  expect(feed.pages[0]?.items[0]?.editedAt).toBe(edited)
})

test('criterion 23 - a title of 2 characters shows the message and sends nothing', async () => {
  render(wrap(<PostEditor id="p1" title="Um título" body="corpo" onDone={() => {}} />))
  const title = screen.getByLabelText('Título')
  await userEvent.clear(title)
  await userEvent.type(title, 'ab')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  expect(screen.getByRole('alert').textContent).toBe('O título precisa ter de 3 a 150 caracteres.')
  expect(calls.updatePost).not.toHaveBeenCalled()
})

test('criterion 24 - any other refusal of a post edit shows the detail', async () => {
  calls.updatePost.mockRejectedValue(problem(403, 'forbidden', 'Você não é o autor.'))
  render(wrap(<PostEditor id="p1" title="Um título" body="corpo" onDone={() => {}} />))
  await userEvent.type(screen.getByLabelText('Texto'), '!')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith('Você não é o autor.'))
  expect(screen.queryByRole('alert')).toBeNull()
})
