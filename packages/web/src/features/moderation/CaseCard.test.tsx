import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { CaseCard } from './CaseCard'

const resolve = vi.hoisted(() => ({
  pending: false,
  dismiss: vi.fn(),
  removeContent: vi.fn(),
  onRefused: undefined as undefined | ((text: string) => void),
}))
vi.mock('./resolveCase', () => ({
  useResolveCase: (_id: string, onRefused: (text: string) => void) => {
    resolve.onRefused = onRefused
    return resolve
  },
}))

function reportCase(extra: Partial<ReportCaseResponse> = {}): ReportCaseResponse {
  return {
    id: 'r1',
    targetType: 'POST',
    targetId: 'p1',
    postId: 'p1',
    targetStatus: 'ACTIVE',
    preview: 'Texto',
    reportCount: 2,
    reasons: { SPAM: 2 },
    firstReportedAt: new Date().toISOString(),
    lastReportedAt: new Date().toISOString(),
    status: 'OPEN',
    resolution: null,
    resolvedAt: null,
    ...extra,
  }
}

beforeEach(() => {
  resolve.pending = false
  resolve.dismiss = vi.fn()
  resolve.removeContent = vi.fn()
})

function Host({ report }: { report: ReportCaseResponse }) {
  const [acting, setActing] = useState(false)
  return (
    <MemoryRouter>
      <CaseCard
        report={report}
        acting={acting}
        onStartActing={() => setActing(true)}
        onStopActing={() => setActing(false)}
      />
    </MemoryRouter>
  )
}

const reasonField = () => screen.getByRole('textbox', { name: 'Motivo da remoção' })

test('criterion 6 - an open case of active content has Ver, Dispensar and Remover conteúdo', () => {
  render(<Host report={reportCase()} />)
  expect(screen.getByRole('link', { name: 'Ver' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Dispensar' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Remover conteúdo' })).toBeTruthy()
})

test('criterion 7 - an open case of content that is gone has only Ver and Dispensar', () => {
  render(<Host report={reportCase({ targetStatus: 'REMOVED_BY_MODERATOR', preview: null })} />)
  expect(screen.getByRole('link', { name: 'Ver' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Dispensar' })).toBeTruthy()
  expect(screen.queryByRole('button', { name: 'Remover conteúdo' })).toBeNull()
})

test('criterion 17 - "Dispensar" resolves at once, with no confirmation', async () => {
  render(<Host report={reportCase()} />)
  await userEvent.click(screen.getByRole('button', { name: 'Dispensar' }))
  expect(resolve.dismiss).toHaveBeenCalledOnce()
  expect(screen.queryByRole('dialog')).toBeNull()
})

test('criterion 18 - "Remover conteúdo" opens the reason form in the card, "Cancelar" closes it', async () => {
  render(<Host report={reportCase()} />)
  expect(screen.queryByRole('textbox')).toBeNull()
  await userEvent.click(screen.getByRole('button', { name: 'Remover conteúdo' }))
  expect(reasonField().getAttribute('placeholder')).toBe('3 a 300 caracteres. Fica no registro da moderação.')
  expect(screen.getByRole('button', { name: 'Remover e resolver' })).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(screen.queryByRole('textbox')).toBeNull()
})

test('criterion 19 - a reason of 2 characters is refused with the sentence and nothing is sent', async () => {
  render(<Host report={reportCase()} />)
  await userEvent.click(screen.getByRole('button', { name: 'Remover conteúdo' }))
  await userEvent.type(reasonField(), 'ab')
  await userEvent.click(screen.getByRole('button', { name: 'Remover e resolver' }))
  expect(screen.getByRole('alert').textContent).toBe('Informe um motivo com 3 a 300 caracteres.')
  expect(resolve.removeContent).not.toHaveBeenCalled()
  await userEvent.type(reasonField(), 'c')
  expect(screen.queryByRole('alert')).toBeNull()
})

test('criterion 20 - a valid reason is sent trimmed', async () => {
  render(<Host report={reportCase()} />)
  await userEvent.click(screen.getByRole('button', { name: 'Remover conteúdo' }))
  await userEvent.type(reasonField(), '  conteúdo ofensivo  ')
  await userEvent.click(screen.getByRole('button', { name: 'Remover e resolver' }))
  expect(resolve.removeContent).toHaveBeenCalledWith('conteúdo ofensivo')
})

test('criterion 21 - while a resolution is sent the buttons of the card are disabled', async () => {
  resolve.pending = true
  render(<Host report={reportCase()} />)
  expect((screen.getByRole('button', { name: 'Dispensar' }) as HTMLButtonElement).disabled).toBe(true)
  expect((screen.getByRole('button', { name: 'Remover conteúdo' }) as HTMLButtonElement).disabled).toBe(true)
})

test('criterion 24 - a refusal shows its sentence in the card and keeps the form and the typed reason', async () => {
  render(<Host report={reportCase()} />)
  await userEvent.click(screen.getByRole('button', { name: 'Remover conteúdo' }))
  await userEvent.type(reasonField(), 'conteúdo ofensivo')
  await userEvent.click(screen.getByRole('button', { name: 'Remover e resolver' }))
  resolve.onRefused?.('Sem conexão com o servidor.')
  const card = screen.getByRole('article')
  expect(await within(card).findByText('Sem conexão com o servidor.')).toBeTruthy()
  expect((reasonField() as HTMLTextAreaElement).value).toBe('conteúdo ofensivo')
})

test('criterion 9 - a resolved case has Ver and nothing to act on', () => {
  render(<Host report={reportCase({ status: 'RESOLVED', resolution: 'DISMISSED' })} />)
  expect(screen.getByRole('link', { name: 'Ver' })).toBeTruthy()
  expect(screen.queryByRole('button')).toBeNull()
})
