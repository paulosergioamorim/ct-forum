import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { ReportButton } from './ReportSheet'

const mocks = vi.hoisted(() => ({ post: vi.fn(), comment: vi.fn() }))
vi.mock('@/api/generated/hooks/useReportPost', () => ({
  useReportPost: () => ({ mutate: mocks.post, isPending: false }),
}))
vi.mock('@/api/generated/hooks/useReportComment', () => ({
  useReportComment: () => ({ mutate: mocks.comment, isPending: false }),
}))

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts, carryToastsInto: () => () => {} }))

type Callbacks = { onSuccess: () => void; onError: (error: unknown) => void }

function refused(status: number, code: string) {
  return new ResponseError({
    data: { status, title: 'x', code, detail: 'detalhe' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

beforeEach(() => {
  mocks.post.mockReset()
  mocks.comment.mockReset()
  toasts.success.mockReset()
  toasts.error.mockReset()
  // jsdom has no modal dialog.
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function close() {
    this.removeAttribute('open')
    this.dispatchEvent(new Event('close'))
  }
})

function renderPostButton() {
  render(
    <ReportButton
      target={{ kind: 'post', id: 'p1', quote: 'Alguém tem as notas?' }}
      ariaLabel="Denunciar post"
      label="Denunciar"
    />,
  )
  return screen.getByRole('button', { name: 'Denunciar post' })
}

test('criterion 26 - the post sheet shows title, quote, four reasons with hints and the counter', async () => {
  const user = userEvent.setup()
  await user.click(renderPostButton())
  const dialog = screen.getByRole('dialog', { name: 'Denunciar' })
  expect(dialog.getAttribute('aria-modal')).toBe('true')
  expect(screen.getByRole('heading', { name: 'Denunciar post' })).toBeTruthy()
  expect(screen.getByText('Alguém tem as notas?')).toBeTruthy()
  expect(screen.getByRole('group', { name: 'Motivo' })).toBeTruthy()
  for (const text of ['Spam', 'Ofensivo', 'Fora do assunto', 'Outro', 'explique nos detalhes']) {
    expect(screen.getByText(text)).toBeTruthy()
  }
  expect(screen.getByText('0/300')).toBeTruthy()
})

test('criterion 26 - the comment sheet is titled for a comment and quotes its text', async () => {
  const user = userEvent.setup()
  render(
    <ReportButton
      target={{ kind: 'comment', id: 'c1', quote: 'texto do comentário' }}
      ariaLabel="Denunciar comentário de @ana"
    />,
  )
  await user.click(screen.getByRole('button', { name: 'Denunciar comentário de @ana' }))
  expect(screen.getByRole('heading', { name: 'Denunciar comentário' })).toBeTruthy()
  expect(screen.getByText('texto do comentário')).toBeTruthy()
})

test('criterion 26 - the details counter follows the text and stops at 300', async () => {
  const user = userEvent.setup()
  await user.click(renderPostButton())
  const box = screen.getByLabelText(/Detalhes/)
  await user.click(box)
  await user.paste('a'.repeat(320))
  expect(screen.getByText('300/300')).toBeTruthy()
})

test('criterion 23 - sending without a reason shows the error under the options and sends nothing', async () => {
  const user = userEvent.setup()
  await user.click(renderPostButton())
  await user.click(screen.getByRole('button', { name: 'Enviar denúncia' }))
  expect(screen.getByRole('alert').textContent).toBe('Escolha um motivo para enviar.')
  expect(mocks.post).not.toHaveBeenCalled()
})

test('criterion 27 - with a reason it sends reason and details, then confirms on success', async () => {
  const user = userEvent.setup()
  await user.click(renderPostButton())
  await user.click(screen.getByRole('button', { name: /Ofensivo/ }))
  await user.type(screen.getByLabelText(/Detalhes/), 'xingou')
  await user.click(screen.getByRole('button', { name: 'Enviar denúncia' }))
  expect(mocks.post).toHaveBeenCalledTimes(1)
  const [vars, callbacks] = mocks.post.mock.calls[0] as [unknown, Callbacks]
  expect(vars).toEqual({ path: { id: 'p1' }, body: { reason: 'OFFENSIVE', details: 'xingou' } })
  act(() => callbacks.onSuccess())
  expect(toasts.success).toHaveBeenCalledWith('Denúncia enviada')
  await vi.waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
})

test('criterion 27 - a comment report goes to reportComment', async () => {
  const user = userEvent.setup()
  render(
    <ReportButton
      target={{ kind: 'comment', id: 'c1', quote: 'x' }}
      ariaLabel="Denunciar comentário de @ana"
    />,
  )
  await user.click(screen.getByRole('button', { name: /Denunciar comentário/ }))
  await user.click(screen.getByRole('button', { name: /Spam/ }))
  await user.click(screen.getByRole('button', { name: 'Enviar denúncia' }))
  expect(mocks.comment.mock.calls[0]?.[0]).toEqual({
    path: { id: 'c1' },
    body: { reason: 'SPAM', details: '' },
  })
  expect(mocks.post).not.toHaveBeenCalled()
})

test.each([
  [409, 'already_reported', 'Você já denunciou isto.'],
  [429, 'rate_limited', 'Muitas denúncias em pouco tempo. Tente de novo em 2 minutos.'],
  [403, 'forbidden', 'Você não pode denunciar agora.'],
])('criterion 28 - a %i answer shows its sentence and keeps the choices', async (status, code, sentence) => {
  const user = userEvent.setup()
  await user.click(renderPostButton())
  await user.click(screen.getByRole('button', { name: /Spam/ }))
  await user.type(screen.getByLabelText(/Detalhes/), 'repetido')
  await user.click(screen.getByRole('button', { name: 'Enviar denúncia' }))
  const callbacks = mocks.post.mock.calls[0]?.[1] as Callbacks
  act(() => callbacks.onError(refused(status, code)))
  expect(toasts.error).toHaveBeenCalledWith(sentence)
  expect(screen.queryByRole('alert')).toBeNull()
  expect(screen.getByRole('button', { name: /Spam/ }).getAttribute('aria-pressed')).toBe('true')
  expect((screen.getByLabelText(/Detalhes/) as HTMLTextAreaElement).value).toBe('repetido')
})

test.each(['Cancelar', 'Fechar'])(
  'criterion 29 - "%s" closes, sends nothing and returns the focus',
  async (name) => {
    const user = userEvent.setup()
    const opener = renderPostButton()
    await user.click(opener)
    await user.click(screen.getByRole('button', { name }))
    await vi.waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(mocks.post).not.toHaveBeenCalled()
    await vi.waitFor(() => expect(document.activeElement).toBe(opener))
  },
)

test('criterion 29 - Escape closes the sheet and returns the focus', async () => {
  const user = userEvent.setup()
  const opener = renderPostButton()
  await user.click(opener)
  // the browser answers Escape on a modal dialog with a cancel event
  screen.getByRole('dialog').dispatchEvent(new Event('cancel', { cancelable: true }))
  await vi.waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  await vi.waitFor(() => expect(document.activeElement).toBe(opener))
})

test('criterion 26 - opening the sheet again starts empty', async () => {
  const user = userEvent.setup()
  await user.click(renderPostButton())
  await user.click(screen.getByRole('button', { name: /Spam/ }))
  await user.type(screen.getByLabelText(/Detalhes/), 'abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  await vi.waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  await user.click(screen.getByRole('button', { name: 'Denunciar post' }))
  expect(screen.getByRole('button', { name: /Spam/ }).getAttribute('aria-pressed')).toBe('false')
  expect((screen.getByLabelText(/Detalhes/) as HTMLTextAreaElement).value).toBe('')
})
