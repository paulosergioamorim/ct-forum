import { expect, test } from 'vitest'
import { ResponseError } from '../api/client'
import { checkCommentEdit, checkPostEdit, editFailure } from './editRules'

const original = { title: 'Um título', body: 'Um texto' }

function refusal(status: number, code: string, detail = 'detalhe do servidor') {
  return new ResponseError({
    data: { status, title: 't', code, detail },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criterion 23 - only the changed fields are sent', () => {
  expect(checkPostEdit({ title: 'Um título', body: 'Outro texto' }, original).changes).toEqual({
    body: 'Outro texto',
  })
  expect(checkPostEdit({ title: 'Novo título', body: 'Um texto' }, original).changes).toEqual({
    title: 'Novo título',
  })
})

test('criterion 23 - an unchanged post cannot be saved', () => {
  const check = checkPostEdit(original, original)
  expect(check.canSave).toBe(false)
  expect(check.changes).toEqual({})
})

test('criterion 23 - a title of 2 characters is refused with the message', () => {
  const check = checkPostEdit({ title: 'ab', body: 'Um texto' }, original)
  expect(check.error).toBe('O título precisa ter de 3 a 150 caracteres.')
})

test('criterion 23 - a title of 151 characters is refused, 150 is not', () => {
  expect(checkPostEdit({ title: 'a'.repeat(151), body: '' }, original).error).not.toBeNull()
  expect(checkPostEdit({ title: 'a'.repeat(150), body: '' }, original).error).toBeNull()
})

test('criterion 23 - a body over 10000 characters is refused', () => {
  expect(checkPostEdit({ title: 'Um título', body: 'a'.repeat(10001) }, original).error).toBe(
    'No máximo 10000 caracteres.',
  )
})

test('criterion 23 - an unchanged or empty comment cannot be saved', () => {
  expect(checkCommentEdit('igual', 'igual').canSave).toBe(false)
  expect(checkCommentEdit('   ', 'igual').canSave).toBe(false)
  expect(checkCommentEdit('novo', 'igual').canSave).toBe(true)
})

test('criterion 23 - a comment over 5000 characters is refused, 5000 is not', () => {
  expect(checkCommentEdit('a'.repeat(5001), 'x').error).toBe('No máximo 5000 caracteres.')
  expect(checkCommentEdit('a'.repeat(5000), 'x').error).toBeNull()
})

test('criterion 24 - edit_window_closed says the 15 minutes are over and keeps the editor', () => {
  expect(editFailure(refusal(422, 'edit_window_closed'))).toEqual({
    text: 'O prazo de 15 minutos para editar terminou.',
    removed: false,
  })
})

test('criterion 24 - content_removed says it was removed and asks to reload the item', () => {
  expect(editFailure(refusal(409, 'content_removed'))).toEqual({
    text: 'Este conteúdo foi apagado ou removido.',
    removed: true,
  })
})

test('criterion 24 - any other refusal shows the detail of the problem', () => {
  expect(editFailure(refusal(403, 'forbidden', 'Você não é o autor.'))).toEqual({
    text: 'Você não é o autor.',
    removed: false,
  })
})
