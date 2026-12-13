import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { DataCard } from './DataCard'
import { answer, refused, show, unanswered } from './testing'

const api = vi.hoisted(() => ({ export: vi.fn() }))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
const file = vi.hoisted(() => ({ save: vi.fn() }))
vi.mock('@/api/generated/clients/exportMyData', () => ({ exportMyData: api.export }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))
vi.mock('./saveFile', () => ({ saveJsonFile: file.save }))

const DATA = {
  generatedAt: '2026-12-13T12:00:00Z',
  profile: null,
  posts: [],
  comments: [{}],
  votes: [],
  attachments: [],
  reports: [],
  notifications: [],
  moderationActions: [],
}

beforeEach(() => vi.resetAllMocks())

const download = () => screen.getByRole<HTMLButtonElement>('button', { name: 'Baixar meus dados' })

test('criteria 2 and 3 - downloads the answer as it came and shows the counts', async () => {
  api.export.mockReturnValue(answer(DATA))
  show(<DataCard />)
  expect(screen.queryByRole('status')).toBeNull()
  await userEvent.click(download())
  const summary = await screen.findByRole('status')
  expect(summary.textContent).toContain('Exportação pronta')
  expect(summary.textContent).toContain('Comentários1')
  expect(summary.textContent).toContain('Os links dos anexos expiram em 5 minutos.')
  expect(file.save).toHaveBeenCalledOnce()
  expect(file.save.mock.calls[0]?.[0]).toMatch(/^forum-meus-dados-\d{4}-\d{2}-\d{2}\.json$/)
  expect(file.save.mock.calls[0]?.[1]).toBe(DATA)
})

test('criterion 4 - the button waits while the export runs', async () => {
  api.export.mockReturnValue(unanswered())
  show(<DataCard />)
  await userEvent.click(download())
  expect(download().disabled).toBe(true)
})

test.each([
  [429, 'rate_limited', 'Limite de 3 exportações seguidas. Tente de novo em 20 minutos.'],
  [500, 'internal_error', 'Detalhe.'],
])(
  'criteria 5 and 6 - a %s is a toast, saves nothing and frees the button',
  async (status, code, sentence) => {
    api.export.mockReturnValue(refused(status, code, { 'Retry-After': '1200' }))
    show(<DataCard />)
    await userEvent.click(download())
    await waitFor(() => expect(toasts.error).toHaveBeenCalledWith(sentence))
    expect(file.save).not.toHaveBeenCalled()
    expect(screen.queryByRole('status')).toBeNull()
    expect(download().disabled).toBe(false)
  },
)
