import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import {
  bandText,
  emptyText,
  isAlreadyRemoved,
  nextPageErrorMessage,
  outcomeText,
  previewText,
  queueErrorMessage,
  reasonChips,
  whenText,
} from './queueRules'

function reportCase(extra: Partial<ReportCaseResponse> = {}): ReportCaseResponse {
  return {
    id: 'r1',
    targetType: 'POST',
    targetId: 'p1',
    postId: 'p1',
    targetStatus: 'ACTIVE',
    preview: 'texto do post',
    reportCount: 2,
    reasons: { SPAM: 2 },
    firstReportedAt: '2026-12-08T10:00:00Z',
    lastReportedAt: '2026-12-08T10:00:00Z',
    status: 'OPEN',
    resolution: null,
    resolvedAt: null,
    ...extra,
  }
}

test('criterion 4 - the band names the kind and the count of reports', () => {
  expect(bandText(reportCase())).toBe('Post · 2 denúncia(s)')
  expect(bandText(reportCase({ targetType: 'COMMENT', reportCount: 3 }))).toBe('Comentário · 3 denúncia(s)')
})

test('criterion 4 - the chips list the most reported reason first with its label', () => {
  const chips = reasonChips(reportCase({ reasons: { SPAM: 1, OFFENSIVE: 2 } }))
  expect(chips).toEqual([
    { label: 'Ofensivo', count: 2 },
    { label: 'Spam', count: 1 },
  ])
})

test('criterion 4 - the four reasons read Spam, Ofensivo, Fora do assunto and Outro; a tie follows the order of the sheet', () => {
  const chips = reasonChips(reportCase({ reasons: { OTHER: 1, OFF_TOPIC: 1, OFFENSIVE: 1, SPAM: 1 } }))
  expect(chips.map((chip) => chip.label)).toEqual(['Spam', 'Ofensivo', 'Fora do assunto', 'Outro'])
})

test('criterion 4 - the time of an open case counts from the last report', () => {
  expect(whenText(reportCase({ lastReportedAt: new Date(Date.now() - 12 * 60_000).toISOString() }))).toBe(
    'última denúncia há 12 min',
  )
})

test('criterion 7 - an open case of content that is not active is already removed', () => {
  expect(isAlreadyRemoved(reportCase())).toBe(false)
  expect(isAlreadyRemoved(reportCase({ targetStatus: 'DELETED_BY_AUTHOR' }))).toBe(true)
  expect(isAlreadyRemoved(reportCase({ targetStatus: 'REMOVED_BY_MODERATOR' }))).toBe(true)
})

test('criterion 7 - with no preview the card says who took the content away', () => {
  expect(previewText(reportCase({ targetStatus: 'DELETED_BY_AUTHOR', preview: null }))).toBe(
    'Conteúdo apagado pelo autor.',
  )
  expect(previewText(reportCase({ targetStatus: 'REMOVED_BY_MODERATOR', preview: null }))).toBe(
    'Conteúdo removido pela moderação.',
  )
  expect(previewText(reportCase())).toBe('texto do post')
})

function rateLimited(retryAfter: string | null) {
  const headers = new Headers()
  if (retryAfter !== null) headers.set('Retry-After', retryAfter)
  return new ResponseError({
    data: { status: 429, title: 't', code: 'rate_limited', detail: 'd' },
    status: 429,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers,
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 9 - a resolved case says what the resolution was, an open one says nothing', () => {
  expect(outcomeText(reportCase({ status: 'RESOLVED', resolution: 'ACTIONED' }))).toBe('conteúdo removido')
  expect(outcomeText(reportCase({ status: 'RESOLVED', resolution: 'DISMISSED' }))).toBe('dispensada')
  expect(outcomeText(reportCase())).toBeNull()
})

test('criterion 9 - the time of a resolved case counts from resolvedAt', () => {
  const twoDays = new Date(Date.now() - 2 * 24 * 60 * 60_000).toISOString()
  expect(whenText(reportCase({ status: 'RESOLVED', resolution: 'DISMISSED', resolvedAt: twoDays }))).toBe(
    'resolvida há 2 dias',
  )
})

test('criteria 10 and 11 - each tab has its own empty title and sentence', () => {
  expect(emptyText('OPEN')).toEqual({
    title: 'Fila vazia',
    sentence: 'Nenhuma denúncia aberta. Bom trabalho.',
  })
  expect(emptyText('RESOLVED')).toEqual({
    title: 'Nada resolvido ainda',
    sentence: 'As denúncias resolvidas aparecem aqui.',
  })
})

test('criterion 15 - a 429 says in how many seconds to try again, in the singular for one', () => {
  expect(queueErrorMessage(rateLimited('30'))).toBe('Muitas consultas. Tente de novo em 30 segundos.')
  expect(queueErrorMessage(rateLimited('1'))).toBe('Muitas consultas. Tente de novo em 1 segundo.')
  expect(queueErrorMessage(rateLimited(null))).toBe('Muitas consultas. Tente de novo em instantes.')
})

test('criterion 15 - a later page that fails says the 429 sentence, or that it could not load more', () => {
  expect(nextPageErrorMessage(rateLimited('5'))).toBe('Muitas consultas. Tente de novo em 5 segundos.')
  expect(nextPageErrorMessage(new Error('boom'))).toBe('Não foi possível carregar mais denúncias.')
})

test('criterion 13 - any other failure shows the detail of the answer', () => {
  expect(queueErrorMessage(new Error('boom'))).toBe('Sem conexão com o servidor.')
})
