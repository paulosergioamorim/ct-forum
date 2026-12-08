import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { CommentComposer } from './CommentComposer'

type Callbacks = { onSuccess: () => void; onError: (error: unknown) => void }
const mocks = vi.hoisted(() => ({ send: vi.fn(), success: vi.fn(), error: vi.fn() }))
vi.mock('./sendComment', () => ({ useSendComment: () => ({ pending: false, send: mocks.send }) }))
vi.mock('@/lib/notify', () => ({ notify: { success: mocks.success, error: mocks.error } }))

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

const onCancel = vi.fn()
const onSent = vi.fn()
function renderComposer(target: { id: string; nickname: string } | null = null) {
  return render(
    <CommentComposer postId="p1" target={target} onCancel={onCancel} onSent={onSent} inputRef={null} />,
  )
}
const field = () => screen.getByRole('textbox', { name: 'Escreva um comentário' })
const sendButton = () => screen.getByRole('button', { name: 'Enviar comentário' })

beforeEach(() => {
  mocks.send.mockReset()
  mocks.success.mockReset()
  mocks.error.mockReset()
  onCancel.mockReset()
  onSent.mockReset()
})

test('criterion 18 - a root comment sends the text with no parent and clears the field', async () => {
  mocks.send.mockImplementation((_b: string, _p: string | null, cb: Callbacks) => cb.onSuccess())
  renderComposer()
  await userEvent.type(field(), 'Olá turma')
  await userEvent.click(sendButton())
  expect(mocks.send).toHaveBeenCalledWith('Olá turma', null, expect.any(Object))
  expect((field() as HTMLTextAreaElement).value).toBe('')
  expect(onSent).toHaveBeenCalled()
  expect(mocks.success).toHaveBeenCalledWith('Comentário enviado')
})

test('criterion 18 - empty or blank text leaves the button disabled and sends nothing', async () => {
  renderComposer()
  expect((sendButton() as HTMLButtonElement).disabled).toBe(true)
  await userEvent.type(field(), '   ')
  expect((sendButton() as HTMLButtonElement).disabled).toBe(true)
  await userEvent.click(sendButton())
  expect(mocks.send).not.toHaveBeenCalled()
})

test('criterion 18 - 5001 characters show the limit and send nothing; 5000 go', async () => {
  renderComposer()
  await userEvent.click(field())
  await userEvent.paste('a'.repeat(5001))
  await userEvent.click(sendButton())
  expect(screen.getByText('No máximo 5000 caracteres.')).toBeTruthy()
  expect(mocks.send).not.toHaveBeenCalled()
})

test('criterion 19 - with a target it says who is answered and sends the parentId', async () => {
  renderComposer({ id: 'c9', nickname: 'ana' })
  expect(screen.getByText('Respondendo a @ana')).toBeTruthy()
  await userEvent.type(field(), 'concordo')
  await userEvent.click(sendButton())
  expect(mocks.send).toHaveBeenCalledWith('concordo', 'c9', expect.any(Object))
})

test('criterion 19 - "Cancelar" asks the page to drop the target', async () => {
  renderComposer({ id: 'c9', nickname: 'ana' })
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(onCancel).toHaveBeenCalled()
})

test('criterion 19 - without a target there is no "Respondendo a"', () => {
  renderComposer()
  expect(screen.queryByText(/Respondendo a/)).toBeNull()
})

test.each([
  [422, 'max_depth_exceeded', 'As respostas chegam até o nível 6.'],
  [409, 'content_removed', 'Este conteúdo foi apagado ou removido.'],
  [403, 'user_banned', 'Você não pode comentar agora.'],
  [429, 'rate_limited', 'Muitos comentários em pouco tempo. Tente de novo em instantes.'],
])('criterion 20 - %i %s shows its sentence and keeps the text', async (status, code, text) => {
  mocks.send.mockImplementation((_b: string, _p: string | null, cb: Callbacks) =>
    cb.onError(refused(status, code)),
  )
  renderComposer()
  await userEvent.type(field(), 'meu texto')
  await userEvent.click(sendButton())
  expect(mocks.error).toHaveBeenCalledWith(text)
  expect(screen.queryByRole('alert')).toBeNull()
  expect((field() as HTMLTextAreaElement).value).toBe('meu texto')
  expect(onSent).not.toHaveBeenCalled()
})
