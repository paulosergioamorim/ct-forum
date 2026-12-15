import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { DeletionCard } from './DeletionCard'
import { answer, refused, show, unanswered } from './testing'

const api = vi.hoisted(() => ({ get: vi.fn(), request: vi.fn(), cancel: vi.fn() }))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/api/generated/clients/getAccountDeletion', () => ({ getAccountDeletion: api.get }))
vi.mock('@/api/generated/clients/requestAccountDeletion', () => ({ requestAccountDeletion: api.request }))
vi.mock('@/api/generated/clients/cancelAccountDeletion', () => ({ cancelAccountDeletion: api.cancel }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

const PENDING = {
  requestedAt: '2026-12-06T12:00:00Z',
  effectiveAt: '2026-12-13T12:00:00Z',
  eraseContent: false,
}
const none = () => refused(404, 'deletion_not_requested')

beforeEach(() => {
  vi.resetAllMocks()
  api.get.mockReturnValue(none())
})

const open = () => show(<DeletionCard nickname="bia_rocha" />)
const button = (name: string) => screen.findByRole<HTMLButtonElement>('button', { name })
const field = () => screen.findByLabelText<HTMLInputElement>('Digite seu apelido (bia_rocha) para confirmar')
const eraseOption = () => button('Apagar também o texto dos meus posts e comentários')
const ask = async () => userEvent.click(await button('Pedir exclusão da conta'))

test('criteria 7 and 8 - no request: the rules, the option off, the field and the button', async () => {
  open()
  expect((await field()).value).toBe('')
  const rules = screen.getAllByRole('listitem').map((rule) => rule.textContent)
  expect(rules).toEqual([
    'Você tem 7 dias para mudar de ideia. Até lá a conta funciona normalmente.',
    'Seus posts e comentários ficam como “usuário removido”, a menos que você marque apagar os textos.',
    'Seus arquivos, votos e notificações são apagados.',
    'O que a moderação removeu fica guardado por até 90 dias.',
  ])
  const option = await eraseOption()
  expect(option.getAttribute('aria-pressed')).toBe('false')
  expect(option.querySelector('svg')).toBeNull()
  await userEvent.click(option)
  expect(option.getAttribute('aria-pressed')).toBe('true')
  expect(option.querySelector('svg')).toBeTruthy()
  await userEvent.click(option)
  expect(option.getAttribute('aria-pressed')).toBe('false')
})

test('criteria 9 and 10 - sends the trimmed nickname and the option, then shows the schedule', async () => {
  api.request.mockReturnValue(answer({ ...PENDING, eraseContent: true }))
  open()
  await userEvent.type(await field(), '  BIA_rocha ')
  await userEvent.click(await eraseOption())
  await ask()
  expect(await screen.findByText('Exclusão agendada')).toBeTruthy()
  expect(api.request.mock.calls[0]?.[0]).toEqual({ body: { nickname: 'BIA_rocha', eraseContent: true } })
  expect(toasts.success).toHaveBeenCalledWith('Exclusão agendada.')
})

test.each([['bia'], ['']])(
  'criterion 11 - "%s" refused: the sentence under the field, nothing lost, no toast',
  async (typed) => {
    api.request.mockReturnValue(refused(422, 'nickname_mismatch'))
    open()
    if (typed) await userEvent.type(await field(), typed)
    await userEvent.click(await eraseOption())
    await ask()
    expect((await screen.findByRole('alert')).textContent).toBe('O apelido não confere.')
    expect((await field()).value).toBe(typed)
    expect((await eraseOption()).getAttribute('aria-pressed')).toBe('true')
    expect(toasts.error).not.toHaveBeenCalled()
    await userEvent.type(await field(), 'x')
    await waitFor(() => expect(screen.queryByRole('alert')).toBeNull())
  },
)

test('criterion 12 - a pending request is shown with its date and what happens to the texts', async () => {
  api.get.mockReturnValue(answer(PENDING))
  open()
  expect(await screen.findByText('Exclusão agendada')).toBeTruthy()
  expect(document.body.textContent).toContain('Sua conta será apagada em 13 de dezembro de 2026.')
  expect(document.body.textContent).toContain('ficarão como “usuário removido”.')
  expect(await button('Cancelar exclusão')).toBeTruthy()
})

test('criterion 13 - cancelling goes back to an empty form', async () => {
  api.request.mockReturnValue(answer(PENDING))
  api.cancel.mockReturnValue(answer(undefined))
  open()
  await userEvent.type(await field(), 'bia_rocha')
  await userEvent.click(await eraseOption())
  await ask()
  await userEvent.click(await button('Cancelar exclusão'))
  expect((await field()).value).toBe('')
  expect((await eraseOption()).getAttribute('aria-pressed')).toBe('false')
  expect(api.cancel).toHaveBeenCalledOnce()
  expect(toasts.success).toHaveBeenLastCalledWith('Exclusão cancelada.')
})

test('criterion 14 - the button that asked waits', async () => {
  api.request.mockReturnValue(unanswered())
  open()
  await ask()
  expect((await button('Pedir exclusão da conta')).disabled).toBe(true)
})

test('criterion 14 - the button that cancels waits', async () => {
  api.get.mockReturnValue(answer(PENDING))
  api.cancel.mockReturnValue(unanswered())
  open()
  await userEvent.click(await button('Cancelar exclusão'))
  expect((await button('Cancelar exclusão')).disabled).toBe(true)
})

test('criterion 15 - a refused request says why and reads the state again', async () => {
  api.request.mockReturnValue(refused(409, 'deletion_already_requested'))
  open()
  await field()
  api.get.mockReturnValue(answer(PENDING))
  await ask()
  expect(await screen.findByText('Exclusão agendada')).toBeTruthy()
  expect(toasts.error).toHaveBeenCalledWith('A exclusão já foi pedida.')
})

test.each([
  [409, 'deletion_in_progress', 'A conta já está sendo apagada.'],
  [404, 'deletion_not_requested', 'Não há pedido de exclusão.'],
])('criterion 15 - a cancellation refused with %s %s', async (status, code, sentence) => {
  api.get.mockReturnValue(answer(PENDING))
  api.cancel.mockReturnValue(refused(status, code))
  open()
  const cancel = await button('Cancelar exclusão')
  api.get.mockReturnValue(none())
  await userEvent.click(cancel)
  expect(await field()).toBeTruthy()
  expect(toasts.error).toHaveBeenCalledWith(sentence)
})

test('criterion 16 - shows that the state is loading', async () => {
  api.get.mockReturnValue(unanswered())
  open()
  expect(screen.getByRole('status').textContent).toBe('Carregando…')
})

test('criterion 16 - a failed read is retried from the card', async () => {
  api.get.mockReturnValue(refused(500, 'internal_error'))
  open()
  expect((await screen.findByRole('alert')).textContent).toContain('Detalhe.')
  api.get.mockReturnValue(none())
  await userEvent.click(await button('Tentar novamente'))
  expect(await field()).toBeTruthy()
})
