import { expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import type { AccountExportResponse } from '@/api/generated/types/AccountExportResponse'
import { exportCounts, exportFileName, exportRefusal } from './exportRules'

// off UTC, so that reading the date in UTC instead of the local one fails on CI too
vi.stubEnv('TZ', 'America/Sao_Paulo')

const list = (length: number) => Array.from({ length }, () => ({})) as never[]

test('criterion 2 - the file name carries the local date, with two digits', () => {
  expect(exportFileName(new Date(2026, 0, 5, 23, 59))).toBe('forum-meus-dados-2026-01-05.json')
  expect(exportFileName(new Date(2026, 11, 13, 0, 1))).toBe('forum-meus-dados-2026-12-13.json')
})

test('criterion 3 - one line per section, each counting its own list', () => {
  const data = {
    profile: { nickname: 'bia' },
    posts: list(2),
    comments: list(3),
    votes: list(4),
    attachments: list(5),
    reports: list(6),
    notifications: list(7),
    moderationActions: list(8),
  } as unknown as AccountExportResponse
  expect(exportCounts(data)).toEqual([
    ['Perfil', 1],
    ['Posts', 2],
    ['Comentários', 3],
    ['Votos', 4],
    ['Anexos', 5],
    ['Denúncias feitas', 6],
    ['Notificações', 7],
    ['Ações de moderação', 8],
  ])
  const empty = { ...data, profile: null, posts: [], moderationActions: [] }
  expect(exportCounts(empty)).toContainEqual(['Perfil', 0])
  expect(exportCounts(empty)).toContainEqual(['Posts', 0])
  expect(exportCounts(empty)).toContainEqual(['Ações de moderação', 0])
})

function failed(status: number, retryAfter?: string) {
  return new ResponseError({
    data: { status, title: 't', code: 'x', detail: 'Detalhe.' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(retryAfter ? { 'Retry-After': retryAfter } : {}),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test.each([
  ['1200', 'Tente de novo em 20 minutos.'],
  ['61', 'Tente de novo em 2 minutos.'],
  ['60', 'Tente de novo em 1 minuto.'],
  [undefined, 'Tente de novo em instantes.'],
])('criterion 5 - Retry-After %s', (retryAfter, wait) => {
  expect(exportRefusal(failed(429, retryAfter))).toBe(`Limite de 3 exportações seguidas. ${wait}`)
})

test('criterion 6 - any other failure says the detail of the answer', () => {
  expect(exportRefusal(failed(500, '1200'))).toBe('Detalhe.')
})
