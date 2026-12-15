import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { localDateTime } from './adminRules'
import { DeletionsScreen } from './DeletionsScreen'
import { answer, refused, show } from './testing'

const api = vi.hoisted(() => ({ list: vi.fn(), confirm: vi.fn() }))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/api/generated/clients/listPendingIdentityDeletions', () => ({
  listPendingIdentityDeletions: api.list,
}))
vi.mock('@/api/generated/clients/confirmIdentityDeletion', () => ({ confirmIdentityDeletion: api.confirm }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

const pendingFor = (sub: string) => ({
  sub,
  erasedAt: new Date(Date.now() - 3 * 3_600_000).toISOString(),
  consoleUrl: `http://keycloak/console/users/${sub}`,
})
const ANA = pendingFor('0192f3a0-7b5e-7c11-9a42-3e8d51c0aa17')
const BIA = pendingFor('0192f9c4-12d0-7e3b-8f61-b2c4d7e09a55')

beforeEach(() => {
  vi.resetAllMocks()
  api.list.mockReturnValue(answer({ items: [ANA, BIA] }))
})

const cards = async () => screen.findAllByRole('article')
const card = async (sub: string) => {
  const all = await cards()
  const found = all.find((article) => article.textContent?.includes(sub))
  if (!found) throw new Error(`no card for ${sub}`)
  return within(found)
}
const ask = async (sub: string) =>
  userEvent.click((await card(sub)).getByRole('button', { name: 'Confirmar exclusão no Keycloak' }))
const questions = () => screen.queryAllByRole('alertdialog')

test('criteria 32 and 34 - "Como funciona" and a card per pending deletion, in the order of the API', async () => {
  show(<DeletionsScreen />)
  const [first, second] = await cards()
  expect(screen.getByRole('heading', { name: 'Como funciona' })).toBeTruthy()
  expect(first?.textContent).toContain(`sub: ${ANA.sub}`)
  expect(second?.textContent).toContain(`sub: ${BIA.sub}`)
  expect(first?.textContent).toContain('apagada na API há 3 h')
  const link = (await card(ANA.sub)).getByRole('link', { name: 'Abrir no console' })
  expect(link.getAttribute('href')).toBe(ANA.consoleUrl)
  expect(link.getAttribute('target')).toBe('_blank')
})

test('criterion 35 - asking shows the question in the card and closes the other one', async () => {
  show(<DeletionsScreen />)
  await ask(ANA.sub)
  await ask(BIA.sub)
  expect(questions()).toHaveLength(1)
  expect((await card(BIA.sub)).getByRole('alertdialog')).toBeTruthy()
  expect((await card(BIA.sub)).getByRole('button', { name: 'Voltar' })).toBeTruthy()
  expect((await card(BIA.sub)).getByRole('button', { name: 'Sim, confirmar' })).toBeTruthy()
})

test('criterion 36 - "Voltar" closes the question without sending', async () => {
  show(<DeletionsScreen />)
  await ask(ANA.sub)
  await userEvent.click(screen.getByRole('button', { name: 'Voltar' }))
  expect(questions()).toEqual([])
  expect(api.confirm).not.toHaveBeenCalled()
})

test('criterion 37 - "Sim, confirmar" confirms that user, takes the card away and says so', async () => {
  show(<DeletionsScreen />)
  await ask(ANA.sub)
  api.confirm.mockReturnValue(answer(undefined))
  api.list.mockReturnValue(answer({ items: [BIA] }))
  await userEvent.click(screen.getByRole('button', { name: 'Sim, confirmar' }))
  await waitFor(() => expect(screen.getAllByRole('article')).toHaveLength(1))
  expect(api.confirm.mock.calls[0]?.[0]).toMatchObject({ path: { sub: ANA.sub } })
  expect(toasts.success).toHaveBeenCalledWith(
    'Confirmado. Em 24 horas a API apaga o que restar e encerra o registro.',
  )
})

test.each([
  [404, 'deletion_not_requested'],
  [409, 'deletion_not_erased'],
])('criterion 38 - a %s %s is a toast and reads the list again', async (status, code) => {
  show(<DeletionsScreen />)
  await ask(ANA.sub)
  api.confirm.mockReturnValue(refused(status, code))
  await userEvent.click(screen.getByRole('button', { name: 'Sim, confirmar' }))
  await waitFor(() => expect(api.list).toHaveBeenCalledTimes(2))
  expect(toasts.error).toHaveBeenCalledWith(expect.stringContaining(`(${code})`))
})

test('criterion 39 - nothing pending says "Nenhuma exclusão pendente"', async () => {
  api.list.mockReturnValue(answer({ items: [] }))
  show(<DeletionsScreen />)
  expect(await screen.findByText('Nenhuma exclusão pendente')).toBeTruthy()
})

test('criterion 40 - a list that does not load shows the error with a retry', async () => {
  api.list.mockReturnValue(refused(500, 'internal_error'))
  show(<DeletionsScreen />)
  expect((await screen.findByRole('alert')).textContent).toContain('Detalhe.')
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeTruthy()
})

test.each([
  [3, 'há 3 h', 'bg-attention-muted', 'bg-destructive-muted'],
  [96, 'há 4 dias', 'bg-destructive-muted', 'bg-attention-muted'],
])(
  'criteria 32-33 - waiting %s h the band reads "%s", in %s, with the date',
  async (hours, text, tone, other) => {
    const erasedAt = new Date(Date.now() - hours * 3_600_000).toISOString()
    api.list.mockReturnValue(answer({ items: [{ ...ANA, erasedAt }] }))
    show(<DeletionsScreen />)
    const band = (await screen.findByText(`apagada na API ${text}`)).parentElement
    expect(band?.className.split(' ')).toContain(tone)
    expect(band?.className.split(' ')).not.toContain(other)
    expect(band?.textContent).toContain(localDateTime(erasedAt))
  },
)

test('criterion 13 - "Sim, confirmar" is disabled while the confirmation is on its way', async () => {
  api.confirm.mockReturnValue({ unwrap: () => new Promise(() => {}) })
  show(<DeletionsScreen />)
  await ask(ANA.sub)
  await userEvent.click(screen.getByRole('button', { name: 'Sim, confirmar' }))
  expect(screen.getByRole('button', { name: 'Sim, confirmar' })).toHaveProperty('disabled', true)
})
