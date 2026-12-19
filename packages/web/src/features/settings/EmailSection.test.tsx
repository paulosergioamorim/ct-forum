import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import axe from 'axe-core'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { getEmailPreferencesQueryKey } from '@/api/generated/hooks/useGetEmailPreferences'
import { EmailSection } from './EmailSection'

const getEmailPreferences = vi.hoisted(() => vi.fn())
const updateEmailPreferences = vi.hoisted(() => vi.fn())
const updateEmailTypePreference = vi.hoisted(() => vi.fn())
vi.mock('@/api/generated/clients/getEmailPreferences', () => ({ getEmailPreferences }))
vi.mock('@/api/generated/clients/updateEmailPreferences', () => ({ updateEmailPreferences }))
vi.mock('@/api/generated/clients/updateEmailTypePreference', () => ({ updateEmailTypePreference }))

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

type Preferences = { enabled: boolean; types: { type: string; enabled: boolean }[] }
const allOn = (): Preferences => ({
  enabled: true,
  types: [
    { type: 'REPLY', enabled: true },
    { type: 'MENTION', enabled: true },
    { type: 'MODERATION', enabled: true },
  ],
})

let client: QueryClient

beforeEach(() => {
  for (const mock of [getEmailPreferences, updateEmailPreferences, updateEmailTypePreference])
    mock.mockReset()
  toasts.success.mockReset()
  toasts.error.mockReset()
  client = new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: Number.POSITIVE_INFINITY },
      mutations: { retry: false },
    },
  })
})

const answer = (body: unknown) => ({ unwrap: () => Promise.resolve(body) })

/** The section with the preferences already in the cache, as the route loader leaves them. */
function renderSection(preferences: Preferences = allOn()) {
  client.setQueryData(getEmailPreferencesQueryKey(), preferences)
  return render(
    <QueryClientProvider client={client}>
      <EmailSection />
    </QueryClientProvider>,
  )
}

const toggle = (name: string) => screen.getByRole('switch', { name })

function refusal(status: number, code: string) {
  return new ResponseError({
    data: { status, title: 't', code, detail: 'detalhe do servidor' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 2 - a box titled Email with the global switch and one switch per type, as the API said', () => {
  renderSection({
    enabled: true,
    types: [
      { type: 'REPLY', enabled: false },
      { type: 'MENTION', enabled: true },
      { type: 'MODERATION', enabled: false },
    ],
  })

  const box = within(screen.getByRole('region', { name: 'Email' }))
  expect(
    box
      .getAllByRole('switch')
      .map((s) => [s.getAttribute('aria-label') ?? s.textContent, s.getAttribute('aria-checked')]),
  ).toHaveLength(4)
  expect(toggle('Receber emails').getAttribute('aria-checked')).toBe('true')
  expect(toggle('Respostas').getAttribute('aria-checked')).toBe('false')
  expect(toggle('Menções').getAttribute('aria-checked')).toBe('true')
  expect(toggle('Avisos de moderação').getAttribute('aria-checked')).toBe('false')
  expect(getEmailPreferences).not.toHaveBeenCalled()
})

test.each([
  [true, false],
  [false, true],
])(
  'criterion 3 - the global switch %s -> %s sends the opposite, shows it at once and toasts',
  async (from, to) => {
    updateEmailPreferences.mockReturnValue(answer({ enabled: to }))
    renderSection({ ...allOn(), enabled: from })

    await userEvent.click(toggle('Receber emails'))

    expect(toggle('Receber emails').getAttribute('aria-checked')).toBe(String(to))
    await waitFor(() => expect(toasts.success).toHaveBeenCalledWith('Preferência salva'))
    expect(updateEmailPreferences.mock.calls[0]?.[0]).toMatchObject({ body: { enabled: to } })
  },
)

test('criterion 4 - a type switch sends its own type and moves alone', async () => {
  updateEmailTypePreference.mockReturnValue(answer({ type: 'MENTION', enabled: false }))
  renderSection()

  await userEvent.click(toggle('Menções'))

  expect(toggle('Menções').getAttribute('aria-checked')).toBe('false')
  expect(toggle('Respostas').getAttribute('aria-checked')).toBe('true')
  expect(toggle('Avisos de moderação').getAttribute('aria-checked')).toBe('true')
  expect(toggle('Receber emails').getAttribute('aria-checked')).toBe('true')
  await waitFor(() => expect(toasts.success).toHaveBeenCalledWith('Preferência salva'))
  expect(updateEmailTypePreference.mock.calls[0]?.[0]).toMatchObject({
    path: { type: 'MENTION' },
    body: { enabled: false },
  })
})

test('criterion 5 - with the global switch off the type switches stay usable and say so, and the choices are kept', async () => {
  updateEmailPreferences.mockImplementation(({ body }) => answer({ enabled: body.enabled }))
  updateEmailTypePreference.mockImplementation(({ path, body }) =>
    answer({ type: path.type, enabled: body.enabled }),
  )
  renderSection({ ...allOn(), types: [{ type: 'REPLY', enabled: false }, ...allOn().types.slice(1)] })

  expect(screen.queryByText(/Nenhum email será enviado/)).toBeNull()
  await userEvent.click(toggle('Receber emails'))

  expect(
    screen.getByText('Nenhum email será enviado enquanto "Receber emails" estiver desligado.'),
  ).toBeTruthy()
  for (const name of ['Respostas', 'Menções', 'Avisos de moderação']) {
    expect((toggle(name) as HTMLButtonElement).disabled).toBe(false)
  }
  await userEvent.click(toggle('Menções'))
  await userEvent.click(toggle('Receber emails'))

  expect(screen.queryByText(/Nenhum email será enviado/)).toBeNull()
  expect(toggle('Respostas').getAttribute('aria-checked')).toBe('false')
  expect(toggle('Menções').getAttribute('aria-checked')).toBe('false')
  expect(updateEmailTypePreference).toHaveBeenCalledTimes(1)
})

test.each([
  ['a refusal (user_banned)', () => Promise.reject(refusal(403, 'user_banned'))],
  ['a network error', () => Promise.reject(new TypeError('Failed to fetch'))],
])('criterion 6 - %s puts the switch back and toasts the failure', async (_name, fail) => {
  updateEmailTypePreference.mockReturnValue({ unwrap: fail })
  renderSection()

  await userEvent.click(toggle('Respostas'))

  await waitFor(() => expect(toasts.error).toHaveBeenCalledWith('Não foi possível salvar. Tente de novo.'))
  expect(toggle('Respostas').getAttribute('aria-checked')).toBe('true')
  expect(toasts.success).not.toHaveBeenCalled()
})

test('criterion 6 - a failed global save puts back the global switch only', async () => {
  updateEmailPreferences.mockReturnValue({ unwrap: () => Promise.reject(refusal(403, 'user_banned')) })
  renderSection({ ...allOn(), types: [{ type: 'REPLY', enabled: false }, ...allOn().types.slice(1)] })

  await userEvent.click(toggle('Receber emails'))

  await waitFor(() => expect(toasts.error).toHaveBeenCalled())
  expect(toggle('Receber emails').getAttribute('aria-checked')).toBe('true')
  expect(toggle('Respostas').getAttribute('aria-checked')).toBe('false')
})

test('criterion 7 - a switch with a save in flight sends no second request, and the others stay usable', async () => {
  let finish: (value: unknown) => void = () => {}
  updateEmailTypePreference.mockImplementation(({ path, body }) => ({
    unwrap: () =>
      path.type === 'REPLY'
        ? new Promise((resolve) => {
            finish = resolve
          })
        : Promise.resolve({ type: path.type, enabled: body.enabled }),
  }))
  renderSection()

  await userEvent.click(toggle('Respostas'))
  await waitFor(() => expect((toggle('Respostas') as HTMLButtonElement).disabled).toBe(true))
  await userEvent.click(toggle('Respostas'))
  await userEvent.click(toggle('Menções'))

  expect(updateEmailTypePreference.mock.calls.filter(([call]) => call.path.type === 'REPLY')).toHaveLength(1)
  expect(toggle('Menções').getAttribute('aria-checked')).toBe('false')
  finish({ type: 'REPLY', enabled: false })
  await waitFor(() => expect((toggle('Respostas') as HTMLButtonElement).disabled).toBe(false))
})

test('criterion 8 - a failed load shows the error in place and a way to try again', async () => {
  getEmailPreferences.mockReturnValueOnce({ unwrap: () => Promise.reject(refusal(500, 'internal_error')) })
  getEmailPreferences.mockReturnValue(answer(allOn()))
  render(
    <QueryClientProvider client={client}>
      <EmailSection />
    </QueryClientProvider>,
  )

  const alert = await screen.findByRole('alert')
  expect(within(alert).getByText('detalhe do servidor')).toBeTruthy()
  expect(screen.getByRole('heading', { name: 'Email' })).toBeTruthy()
  await userEvent.click(within(alert).getByRole('button', { name: 'Tentar novamente' }))

  expect(await screen.findByRole('switch', { name: 'Receber emails' })).toBeTruthy()
})

test('criterion 10 - a switch is reached by keyboard and axe finds nothing serious', async () => {
  updateEmailTypePreference.mockReturnValue(answer({ type: 'REPLY', enabled: false }))
  const { container } = renderSection()

  toggle('Respostas').focus()
  await userEvent.keyboard(' ')

  expect(toggle('Respostas').getAttribute('aria-checked')).toBe('false')
  const result = await axe.run(container, {
    rules: { 'color-contrast': { enabled: false }, region: { enabled: false } },
  })
  expect(result.violations.filter((v) => v.impact === 'critical' || v.impact === 'serious')).toEqual([])
})
