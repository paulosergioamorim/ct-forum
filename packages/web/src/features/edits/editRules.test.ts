import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import { canSaveComment, changesOfPost, editFailure } from './editRules'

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

test('criterion 17 - only the changed fields are sent', () => {
  expect(changesOfPost({ title: 'Um título', body: 'Outro texto' }, original).changes).toEqual({
    body: 'Outro texto',
  })
  expect(changesOfPost({ title: 'Novo título', body: 'Um texto' }, original).changes).toEqual({
    title: 'Novo título',
  })
})

test('criterion 18 - an unchanged post cannot be saved', () => {
  const edit = changesOfPost(original, original)
  expect(edit.canSave).toBe(false)
  expect(edit.changes).toEqual({})
  expect(changesOfPost({ title: '  Um título ', body: 'Um texto' }, original).canSave).toBe(false)
})

test('criteria 16, 18 - an unchanged or blank comment cannot be saved', () => {
  expect(canSaveComment('igual', 'igual')).toBe(false)
  expect(canSaveComment('   ', 'igual')).toBe(false)
  expect(canSaveComment('novo', 'igual')).toBe(true)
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
