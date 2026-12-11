import { expect, test } from 'vitest'
import { ResponseError } from '@/api/client'
import { ABOUT_MAX, BIO_MAX, profileResolver, refusalOf, toRequest, valuesOf } from './profileForm'

const me = { nickname: 'bia', courseId: null, about: null, bio: null }

async function errorsOf(values: ReturnType<typeof valuesOf>) {
  const result = await profileResolver(values, undefined, {
    fields: {},
    shouldUseNativeValidation: false,
    criteriaMode: 'firstError',
  })
  return result.errors as Record<string, { message: string }>
}

function refused(status: number, code: string, detail = 'x') {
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

test('the bounds are the ones of the API schema', () => {
  expect(ABOUT_MAX).toBe(160)
  expect(BIO_MAX).toBe(5000)
})

test('a nickname with a space is refused with the sentence of the prototype', async () => {
  const errors = await errorsOf({ ...valuesOf(me), nickname: 'a b' })
  expect(errors.nickname?.message).toBe('Use 3 a 30 letras, números ou _ (validation_failed).')
})

test('161 characters of about and 5001 of bio are refused; 160 and 5000 are not', async () => {
  expect(await errorsOf({ ...valuesOf(me), about: 'a'.repeat(160), bio: 'b'.repeat(5000) })).toEqual({})
  const errors = await errorsOf({ ...valuesOf(me), about: 'a'.repeat(161), bio: 'b'.repeat(5001) })
  expect(errors.about?.message).toBe('O sobre você pode ter no máximo 160 caracteres.')
  expect(errors.bio?.message).toBe('A bio pode ter no máximo 5000 caracteres.')
})

test('an empty text is sent empty, so the API clears it', () => {
  expect(toRequest(valuesOf(me))).toEqual({ nickname: 'bia', about: '', bio: '' })
  expect(toRequest({ ...valuesOf(me), courseId: 'c1', about: 'oi' })).toEqual({
    nickname: 'bia',
    courseId: 'c1',
    about: 'oi',
    bio: '',
  })
})

test('a refusal says its sentence and the field it is about', () => {
  expect(refusalOf(refused(409, 'nickname_taken'))).toEqual({
    field: 'nickname',
    sentence: 'Esse apelido já está em uso (nickname_taken).',
  })
  expect(refusalOf(refused(400, 'html_not_allowed')).field).toBe('bio')
  expect(refusalOf(refused(400, 'image_not_allowed')).sentence).toBe('A bio não aceita imagens.')
  expect(refusalOf(refused(403, 'user_banned'))).toEqual({
    field: null,
    sentence: 'Você não pode alterar o perfil agora.',
  })
})
