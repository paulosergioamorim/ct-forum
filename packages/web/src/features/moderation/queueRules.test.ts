import { expect, test } from 'vitest'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { bandText, isAlreadyRemoved, previewText, reasonChips, whenText } from './queueRules'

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
