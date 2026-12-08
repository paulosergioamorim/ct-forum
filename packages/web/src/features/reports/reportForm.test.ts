import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import { DETAILS_MAX, REASONS, reportErrorMessage, reportResolver } from './reportForm'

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

const options = { fields: {}, shouldUseNativeValidation: false }
const check = (values: object) => reportResolver(values as never, undefined, options)

test('criterion 23 - no reason is an error, a reason is valid', async () => {
  expect((await check({ details: '' })).errors.reason?.message).toBe('Escolha um motivo para enviar.')
  expect((await check({ reason: 'SPAM', details: '' })).errors).toEqual({})
})

test('criterion 24 - details of 300 characters pass, 301 are refused; the field stops at the same number', async () => {
  expect((await check({ reason: 'SPAM', details: 'a'.repeat(300) })).errors).toEqual({})
  expect((await check({ reason: 'SPAM', details: 'a'.repeat(301) })).errors.details?.message).toBe(
    'No máximo 300 caracteres.',
  )
  expect(DETAILS_MAX).toBe(300)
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
