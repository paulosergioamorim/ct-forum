import { expect, test } from 'vitest'
import { ResponseError } from '../api/client'
import { canUse, isDirty, postRefusal, toRequest, validatePost } from './newPostForm'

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

const ok = { categoryId: 'c1', body: '' }

test('criterion 4 - title of 3 to 150 characters after trim', () => {
  expect(validatePost({ ...ok, title: '  ab  ' }).title).toBeDefined()
  expect(validatePost({ ...ok, title: 'abc' }).title).toBeUndefined()
  expect(validatePost({ ...ok, title: 'a'.repeat(150) }).title).toBeUndefined()
  expect(validatePost({ ...ok, title: 'a'.repeat(151) }).title).toBeDefined()
})

test('criterion 5 - no category and a short title give both sentences', () => {
  expect(validatePost({ categoryId: null, title: 'a', body: '' })).toEqual({
    category: 'Escolha uma categoria.',
    title: 'O título precisa de 3 a 150 caracteres.',
  })
})

test('criterion 6 - 10000 characters of text pass, 10001 are stopped', () => {
  expect(validatePost({ ...ok, title: 'abc', body: 'a'.repeat(10000) })).toEqual({})
  expect(validatePost({ ...ok, title: 'abc', body: 'a'.repeat(10001) }).body).toBe(
    'O texto pode ter no máximo 10000 caracteres.',
  )
})

test('criterion 4 - the request carries the trimmed title and no body for a blank text', () => {
  expect(toRequest({ categoryId: 'c1', title: ' abc ', body: ' \n' }, [])).toEqual({ title: 'abc' })
  expect(toRequest({ categoryId: 'c1', title: 'abc', body: 'oi' }, ['a1', 'a2'])).toEqual({
    title: 'abc',
    body: 'oi',
    attachmentIds: ['a1', 'a2'],
  })
})

test('criterion 12 - a closed category refuses a student of another course or without one', () => {
  const closed = { allowedCourseIds: ['k1'] }
  expect(canUse(closed, { roles: ['STUDENT'], courseId: 'k2' })).toBe(false)
  expect(canUse(closed, { roles: ['STUDENT'], courseId: null })).toBe(false)
  expect(canUse(closed, { roles: ['STUDENT'], courseId: 'k1' })).toBe(true)
  expect(canUse(closed, { roles: ['MODERATOR'], courseId: null })).toBe(true)
  expect(canUse(closed, { roles: ['ADMIN'], courseId: 'k2' })).toBe(true)
  expect(canUse({ allowedCourseIds: [] }, { roles: ['STUDENT'], courseId: null })).toBe(true)
})

test('criterion 13 - the form is dirty with a title, a text or a file', () => {
  const empty = { categoryId: 'c1', title: ' ', body: '' }
  expect(isDirty(empty, 0)).toBe(false)
  expect(isDirty({ ...empty, title: 'a' }, 0)).toBe(true)
  expect(isDirty({ ...empty, body: 'a' }, 0)).toBe(true)
  expect(isDirty(empty, 1)).toBe(true)
})

test('criteria 9, 10, 22 - each refusal has its sentence', () => {
  expect(postRefusal(refused(429, 'rate_limited'))).toBe(
    'Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos.',
  )
  expect(postRefusal(refused(403, 'user_banned'))).toBe('Você não pode publicar agora.')
  expect(postRefusal(refused(403, 'course_not_allowed'))).toBe(
    'Esta categoria não aceita posts do seu curso.',
  )
  expect(postRefusal(refused(404, 'category_not_found'))).toBe('Esta categoria não existe mais.')
  expect(postRefusal(refused(422, 'attachment_not_usable'))).toBe(
    'Algum anexo não pode ser usado. Remova-o e tente de novo.',
  )
  expect(postRefusal(refused(422, 'attachment_limit_exceeded'))).toBe(
    'Algum anexo não pode ser usado. Remova-o e tente de novo.',
  )
  expect(
    postRefusal(refused(400, 'validation_failed', { errors: [{ field: 'title', detail: 'primeiro' }] })),
  ).toBe('primeiro')
  expect(postRefusal(refused(400, 'validation_failed'))).toBe('detalhe')
})
