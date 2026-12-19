import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import type { NotificationResponse } from '@/api/generated/types/NotificationResponse'
import {
  cardKind,
  emptyText,
  excerptText,
  headlineText,
  listErrorMessage,
  readFailureMessage,
  unreadTabLabel,
} from './notificationRules'

function notification(extra: Partial<NotificationResponse> = {}): NotificationResponse {
  return {
    id: 'n1',
    type: 'REPLY',
    sourceType: 'COMMENT',
    sourceId: 'c1',
    postId: 'p1',
    actor: { id: 'u1', nickname: 'rafa_lima' },
    preview: 'Tenho as da turma da manhã.',
    replyTo: 'POST',
    status: 'ACTIVE',
    createdAt: '2026-12-08T10:00:00Z',
    read: false,
    moderationAction: null,
    contentTitle: null,
    ...extra,
  }
}

test('criterion 15 - a reply says whether it answers the post or the comment', () => {
  expect(headlineText(notification())).toBe('@rafa_lima respondeu ao seu post')
  expect(headlineText(notification({ replyTo: 'COMMENT', actor: { id: 'u2', nickname: 'marina_s' } }))).toBe(
    '@marina_s respondeu ao seu comentário',
  )
})

test('criterion 15 - a mention says whether it is in a comment or in a post', () => {
  const prof = { id: 'u3', nickname: 'prof_helena' }
  const coord = { id: 'u4', nickname: 'coord_lab' }
  expect(
    headlineText(notification({ type: 'MENTION', replyTo: null, actor: prof, sourceType: 'COMMENT' })),
  ).toBe('@prof_helena mencionou você em um comentário')
  expect(
    headlineText(notification({ type: 'MENTION', replyTo: null, actor: coord, sourceType: 'POST' })),
  ).toBe('@coord_lab mencionou você em um post')
})

test('criterion 15 - no actor reads "Alguém"', () => {
  expect(headlineText(notification({ actor: null }))).toBe('Alguém respondeu ao seu post')
})

test('criterion 15 - the excerpt is the preview, nothing when there is none or the content is gone', () => {
  expect(excerptText(notification())).toBe('Tenho as da turma da manhã.')
  expect(excerptText(notification({ preview: null }))).toBeNull()
  expect(excerptText(notification({ status: 'DELETED_BY_AUTHOR', preview: 'ainda aqui' }))).toBeNull()
  expect(excerptText(notification({ status: 'REMOVED_BY_MODERATOR', preview: 'ainda aqui' }))).toBeNull()
})

test('criterion 15 - the kind of the card follows the state first and the type after', () => {
  expect(cardKind(notification())).toBe('reply')
  expect(cardKind(notification({ type: 'MENTION', replyTo: null }))).toBe('mention')
  expect(cardKind(notification({ status: 'DELETED_BY_AUTHOR', actor: null }))).toBe('removed')
  expect(cardKind(notification({ type: 'MENTION', status: 'REMOVED_BY_MODERATOR' }))).toBe('removed')
})

function rateLimited(retryAfter: string) {
  return new ResponseError({
    data: { status: 429, title: 't', code: 'rate_limited', detail: 'd' },
    status: 429,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers({ 'Retry-After': retryAfter }),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('a 429 says in how many seconds to try again, other errors say their detail', () => {
  expect(listErrorMessage(rateLimited('7'))).toBe('Muitas consultas. Tente de novo em 7 segundos.')
  expect(readFailureMessage(rateLimited('1'))).toBe(
    'Muitas ações em pouco tempo. Tente de novo em 1 segundo.',
  )
  expect(listErrorMessage(new Error('x'))).toBe('Sem conexão com o servidor.')
})

test('criterion 22 - the tab "Não lidas" carries the count once it is known', () => {
  expect(unreadTabLabel(3)).toBe('Não lidas (3)')
  expect(unreadTabLabel(0)).toBe('Não lidas (0)')
  expect(unreadTabLabel(undefined)).toBe('Não lidas')
})

test('criteria 14 and 25 - each tab says its own empty state', () => {
  expect(emptyText('ALL')).toEqual({
    title: 'Nenhuma notificação',
    sentence: 'Respostas e menções aparecem aqui.',
  })
  expect(emptyText('UNREAD')).toEqual({ title: 'Tudo em dia', sentence: 'Nenhuma notificação não lida.' })
})

const moderation = (extra: Partial<NotificationResponse>) =>
  notification({
    type: 'MODERATION',
    sourceType: 'MODERATION_ACTION',
    actor: null,
    preview: null,
    replyTo: null,
    status: null,
    ...extra,
  })

test('S2 criterion 13 - a moderation notice says what the moderation did, with the title', () => {
  expect(
    headlineText(moderation({ moderationAction: 'REMOVE_POST', contentTitle: 'Dúvida de cálculo' })),
  ).toBe('A moderação removeu seu post “Dúvida de cálculo”')
  expect(
    headlineText(moderation({ moderationAction: 'REMOVE_COMMENT', contentTitle: 'Dúvida de cálculo' })),
  ).toBe('A moderação removeu seu comentário em “Dúvida de cálculo”')
  expect(headlineText(moderation({ moderationAction: 'BAN', postId: null }))).toBe('Sua conta foi suspensa')
  expect(headlineText(moderation({ moderationAction: 'UNBAN', postId: null }))).toBe(
    'Sua suspensão foi retirada',
  )
})

test('S2 criterion 13 - a moderation notice has the block icon and no excerpt', () => {
  const notice = moderation({ moderationAction: 'BAN', postId: null })
  expect(cardKind(notice)).toBe('moderation')
  expect(excerptText(notice)).toBeNull()
})
