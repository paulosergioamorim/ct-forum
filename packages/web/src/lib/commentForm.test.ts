import { expect, test } from 'vitest'
import { ResponseError } from '../api/client'
import { canSend, commentRefusal, validateComment } from './commentForm'

function refused(status: number, code: string, extra: Record<string, unknown> = {}) {
  return new ResponseError({
    data: { status, title: 't', code, detail: 'detalhe', ...extra },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 18 - empty or blank text cannot be sent', () => {
  expect(canSend('')).toBe(false)
  expect(canSend('  \n\t ')).toBe(false)
  expect(canSend(' oi ')).toBe(true)
})

test('criterion 18 - 5000 characters pass, 5001 are stopped', () => {
  expect(validateComment('a'.repeat(5000))).toBeNull()
  expect(validateComment('a'.repeat(5001))).toBe('No máximo 5000 caracteres.')
})

test('criterion 20 - each refusal has its sentence', () => {
  expect(commentRefusal(refused(422, 'max_depth_exceeded'))).toBe('As respostas chegam até o nível 6.')
  expect(commentRefusal(refused(409, 'content_removed'))).toBe('Este conteúdo foi apagado ou removido.')
  expect(commentRefusal(refused(403, 'user_banned'))).toBe('Você não pode comentar agora.')
  expect(commentRefusal(refused(429, 'rate_limited'))).toBe(
    'Muitos comentários em pouco tempo. Tente de novo em instantes.',
  )
})

test('criterion 20 - a 400 shows the first error detail, or the detail without errors', () => {
  const errors = [
    { field: 'body', detail: 'primeiro' },
    { field: 'x', detail: 'segundo' },
  ]
  expect(commentRefusal(refused(400, 'validation_failed', { errors }))).toBe('primeiro')
  expect(commentRefusal(refused(400, 'validation_failed'))).toBe('detalhe')
})
