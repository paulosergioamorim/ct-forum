import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { ModeratorMenu } from './ModeratorMenu'

const calls = vi.hoisted(() => ({ removePost: vi.fn(), removeComment: vi.fn() }))
vi.mock('@/api/generated/hooks/useRemovePost', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useRemovePost: (o: never) =>
      useMutation({ mutationFn: calls.removePost, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useRemoveComment', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useRemoveComment: (o: never) =>
      useMutation({ mutationFn: calls.removeComment, ...(o as { mutation: object }).mutation }),
  }
})

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts, carryToastsInto: () => () => {} }))

let client = new QueryClient()
beforeEach(() => {
  calls.removePost.mockReset()
  calls.removeComment.mockReset()
  toasts.success.mockReset()
  toasts.error.mockReset()
  // jsdom has no modal dialog
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
  client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
})

function refusal(status: number, code: string, retryAfter?: string) {
  const headers = new Headers()
  if (retryAfter) headers.set('Retry-After', retryAfter)
  return new ResponseError({
    data: { status, title: 't', code, detail: 'detalhe do servidor' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers,
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

function renderMenu(kind: 'post' | 'comment' = 'post') {
  return render(
    <QueryClientProvider client={client}>
      <ModeratorMenu kind={kind} id="x1" />
    </QueryClientProvider>,
  )
}

async function openDialog(kind: 'post' | 'comment' = 'post') {
  renderMenu(kind)
  await userEvent.click(
    screen.getByRole('button', {
      name: kind === 'post' ? 'Mais opções do post' : 'Mais opções do comentário',
    }),
  )
  await userEvent.click(screen.getByRole('menuitem', { name: 'Remover (moderação)' }))
}

const reasonField = () => screen.getByRole('textbox', { name: 'Motivo da remoção' })

test('criteria 26 and 27 - the menu has the single item "Remover (moderação)"', async () => {
  renderMenu()
  await userEvent.click(screen.getByRole('button', { name: 'Mais opções do post' }))
  expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['Remover (moderação)'])
})

test('criterion 28 - the dialog is titled for the post or the comment and asks the reason', async () => {
  await openDialog('post')
  expect(screen.getByRole('heading', { name: 'Remover este post?' })).toBeTruthy()
  expect(reasonField().getAttribute('placeholder')).toBe('3 a 300 caracteres. Fica no registro da moderação.')
  expect(screen.getByRole('button', { name: 'Cancelar' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Remover' })).toBeTruthy()
})

test('criterion 28 - for a comment the title says comment', async () => {
  await openDialog('comment')
  expect(screen.getByRole('heading', { name: 'Remover este comentário?' })).toBeTruthy()
})

test('criterion 29 - a valid reason is sent trimmed to removePost, the post and the feed are read again and the dialog closes', async () => {
  calls.removePost.mockResolvedValue(undefined)
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  await openDialog('post')
  await userEvent.type(reasonField(), '  conteúdo ofensivo  ')
  await userEvent.click(screen.getByRole('button', { name: 'Remover' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  expect(calls.removePost.mock.calls[0]?.[0]).toEqual({
    path: { id: 'x1' },
    body: { reason: 'conteúdo ofensivo' },
  })
  expect(invalidate.mock.calls.map((call) => call[0]?.queryKey)).toEqual([
    [{ url: '/api/v1/posts/:id', params: { id: 'x1' } }],
    [{ url: '/api/v1/posts' }, 'feed'],
  ])
})

test('criterion 29 - a comment goes to removeComment and the comments are read again', async () => {
  calls.removeComment.mockResolvedValue(undefined)
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  await openDialog('comment')
  await userEvent.type(reasonField(), 'spam')
  await userEvent.click(screen.getByRole('button', { name: 'Remover' }))
  await waitFor(() => expect(calls.removeComment).toHaveBeenCalled())
  expect(calls.removeComment.mock.calls[0]?.[0]).toEqual({ path: { id: 'x1' }, body: { reason: 'spam' } })
  await waitFor(() => expect(toasts.success).toHaveBeenCalledWith('Comentário removido'))
  await waitFor(() => expect(invalidate).toHaveBeenCalled())
  expect(invalidate.mock.calls[0]?.[0]?.queryKey).toEqual([{ url: '/api/v1/posts/comments' }])
})

test('criterion 30 - a reason that is too short shows the sentence and sends nothing', async () => {
  await openDialog('post')
  await userEvent.type(reasonField(), 'ab')
  await userEvent.click(screen.getByRole('button', { name: 'Remover' }))
  expect(screen.getByText('Informe um motivo com 3 a 300 caracteres.')).toBeTruthy()
  expect(calls.removePost).not.toHaveBeenCalled()
})

test('criterion 31 - content that is already gone says so and the post is read again', async () => {
  calls.removePost.mockRejectedValue(refusal(409, 'content_removed'))
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  await openDialog('post')
  await userEvent.type(reasonField(), 'spam')
  await userEvent.click(screen.getByRole('button', { name: 'Remover' }))
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith('O conteúdo já foi removido.'))
  expect(invalidate).toHaveBeenCalled()
})

test.each([
  [refusal(403, 'forbidden'), 'detalhe do servidor'],
  [refusal(404, 'post_not_found'), 'detalhe do servidor'],
  [refusal(429, 'rate_limited', '12'), 'Muitas ações em pouco tempo. Tente de novo em 12 segundos.'],
])('criterion 32 - a refusal shows its sentence and keeps the typed reason', async (error, sentence) => {
  calls.removePost.mockRejectedValue(error)
  await openDialog('post')
  await userEvent.type(reasonField(), 'spam')
  await userEvent.click(screen.getByRole('button', { name: 'Remover' }))
  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith(sentence))
  expect(screen.queryByRole('alert')).toBeNull()
  expect((reasonField() as HTMLTextAreaElement).value).toBe('spam')
})
