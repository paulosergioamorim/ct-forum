import { expect, test } from 'vitest'
import { ResponseError } from '../api/client'
import { clampDetails, REASONS, reportErrorMessage, validate } from './reportForm'

function refused(status: number, code: string, detail = 'detalhe do servidor') {
  return new ResponseError({
    data: { status, title: 'x', code, detail },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 26 - the four reasons carry the labels and hints of the prototype', () => {
  expect(REASONS.map((r) => [r.value, r.label, r.hint])).toEqual([
    ['SPAM', 'Spam', 'propaganda ou conteúdo repetido'],
    ['OFFENSIVE', 'Ofensivo', 'ataque, assédio ou discriminação'],
    ['OFF_TOPIC', 'Fora do assunto', 'não pertence a esta categoria'],
    ['OTHER', 'Outro', 'explique nos detalhes'],
  ])
})

test('criterion 27 - no reason is an error, a reason is valid', () => {
  expect(validate({ reason: null })).toBe('Escolha um motivo para enviar.')
  expect(validate({ reason: 'SPAM' })).toBeNull()
})

test('criterion 27 - details are cut at 300 characters', () => {
  expect(clampDetails('a'.repeat(301))).toHaveLength(300)
  expect(clampDetails('curto')).toBe('curto')
})

test('criterion 28 - each refusal maps to its sentence', () => {
  expect(reportErrorMessage(refused(409, 'already_reported'))).toBe('Você já denunciou isto.')
  expect(reportErrorMessage(refused(429, 'rate_limited'))).toBe(
    'Muitas denúncias em pouco tempo. Tente de novo em 2 minutos.',
  )
  expect(reportErrorMessage(refused(403, 'forbidden'))).toBe('Você não pode denunciar agora.')
  expect(reportErrorMessage(refused(404, 'post_not_found', 'Post não encontrado.'))).toBe(
    'Post não encontrado.',
  )
})

test('criterion 28 - a call that got no answer shows the connection sentence', () => {
  expect(reportErrorMessage(new TypeError('failed'))).toBe('Sem conexão com o servidor.')
})
