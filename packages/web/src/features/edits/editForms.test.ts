import { expect, test } from 'vitest'
import { commentResolver, postResolver } from './editForms'

const options = { fields: {}, shouldUseNativeValidation: false }
const checkPost = (values: { title: string; body: string }) => postResolver(values, undefined, options)
const checkComment = (body: string) => commentResolver({ body }, undefined, options)

test('criterion 19 - a title of 2 characters is refused with the sentence, 3 and 150 are not, 151 is', async () => {
  const sentence = 'O título precisa ter de 3 a 150 caracteres.'
  expect((await checkPost({ title: 'ab', body: '' })).errors.title?.message).toBe(sentence)
  expect((await checkPost({ title: '  ab ', body: '' })).errors.title?.message).toBe(sentence)
  expect((await checkPost({ title: 'abc', body: '' })).errors.title).toBeUndefined()
  expect((await checkPost({ title: 'a'.repeat(150), body: '' })).errors.title).toBeUndefined()
  expect((await checkPost({ title: 'a'.repeat(151), body: '' })).errors.title?.message).toBe(sentence)
})

test('criterion 19 - a body over 10000 characters is refused, 10000 is not', async () => {
  const title = 'Um título'
  expect((await checkPost({ title, body: 'a'.repeat(10000) })).errors).toEqual({})
  expect((await checkPost({ title, body: 'a'.repeat(10001) })).errors.body?.message).toBe(
    'No máximo 10000 caracteres.',
  )
})

test('criterion 20 - a comment over 5000 characters is refused, 5000 is not', async () => {
  expect((await checkComment('a'.repeat(5000))).errors).toEqual({})
  expect((await checkComment('a'.repeat(5001))).errors.body?.message).toBe('No máximo 5000 caracteres.')
})
