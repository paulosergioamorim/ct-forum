import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import { canUse, descriptionsOf, isDirty, newPostResolver, postRefusal, toRequest } from './newPostForm'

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

const CATEGORY = '0b6f0f0e-1c2d-4e3f-8a4b-5c6d7e8f9a0b'
const ok = { categoryId: CATEGORY, body: '' }

const check = (values: { categoryId: string; title: string; body: string }) =>
  newPostResolver(values, undefined, { fields: {}, shouldUseNativeValidation: false })

test('criterion 9 - title of 3 to 150 characters after trim', async () => {
  expect((await check({ ...ok, title: '  ab  ' })).errors.title?.message).toBe(
    'O título precisa de 3 a 150 caracteres.',
  )
  expect((await check({ ...ok, title: 'abc' })).errors.title).toBeUndefined()
  expect((await check({ ...ok, title: 'a'.repeat(150) })).errors.title).toBeUndefined()
  expect((await check({ ...ok, title: 'a'.repeat(151) })).errors.title?.message).toBe(
    'O título precisa de 3 a 150 caracteres.',
  )
})

test('criterion 8 - no category and a short title give both sentences', async () => {
  const { errors } = await check({ categoryId: '', title: 'a', body: '' })
  expect(errors.categoryId?.message).toBe('Escolha uma categoria.')
  expect(errors.title?.message).toBe('O título precisa de 3 a 150 caracteres.')
})

test('criterion 10 - 10000 characters of text pass, 10001 are stopped', async () => {
  expect((await check({ ...ok, title: 'abc', body: 'a'.repeat(10000) })).errors).toEqual({})
  expect((await check({ ...ok, title: 'abc', body: 'a'.repeat(10001) })).errors.body?.message).toBe(
    'O texto pode ter no máximo 10000 caracteres.',
  )
})

test('criterion 9 - the values it hands on carry the title without the blanks around it', async () => {
  const { values } = await check({ ...ok, title: '  Meu post ' })
  expect(values).toMatchObject({ title: 'Meu post' })
})

test('criterion 11 - the request carries the trimmed title and no body for a blank text', () => {
  expect(toRequest({ categoryId: CATEGORY, title: ' abc ', body: ' \n' }, [])).toEqual({ title: 'abc' })
  expect(toRequest({ categoryId: CATEGORY, title: 'abc', body: 'oi' }, ['a1', 'a2'])).toEqual({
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

test('criterion 9 - a description of 300 characters passes, 301 are stopped with the sentence of the schema number', async () => {
  const values = { ...ok, title: 'abc' }
  expect((await check({ ...values, alts: { k0: 'a'.repeat(300) } } as never)).errors.alts).toBeUndefined()
  const refusedValues = await check({ ...values, alts: { k0: 'a'.repeat(301) } } as never)
  expect((refusedValues.errors.alts as unknown as Record<string, { message: string }>).k0?.message).toBe(
    'A descrição pode ter no máximo 300 caracteres.',
  )
})

test('criterion 8 - only a ready image with a typed description is sent, trimmed', () => {
  const rows = [
    { key: 0, id: 'a', type: 'image/png' },
    { key: 1, id: 'b', type: 'image/webp' },
    { key: 2, id: 'c', type: 'application/pdf' },
    { key: 3, type: 'image/png' },
    { key: 4, id: 'e', type: 'image/jpeg' },
  ]
  const alts = { k0: '  um gráfico ', k1: '   ', k2: 'resumo', k3: 'sem id', k4: undefined }
  expect(descriptionsOf(rows, alts)).toEqual([{ id: 'a', altText: 'um gráfico' }])
})
