import { expect, test } from 'vitest'
import * as z from 'zod/mini'
import { createCommentRequestSchema } from '@/api/generated/zod/createCommentRequestSchema'
import { createPostRequestSchema } from '@/api/generated/zod/createPostRequestSchema'
import { lengthLimitsOf, sentencesOf } from './formMessages'

const parse = (body: string) =>
  z.safeParse(
    createCommentRequestSchema,
    { body },
    {
      error: sentencesOf({
        body: { too_big: (issue) => `No máximo ${issue.maximum} caracteres.` },
      }),
    },
  )

function firstMessage(result: ReturnType<typeof parse>) {
  return result.error?.issues[0]?.message
}

test('criterion 2 - 5000 characters raise no issue, 5001 give the sentence with the schema limit', () => {
  expect(parse('a'.repeat(5000)).success).toBe(true)
  expect(firstMessage(parse('a'.repeat(5001)))).toBe('No máximo 5000 caracteres.')
})

test('criterion 2 - an issue the sentences do not name keeps the schema default', () => {
  const message = firstMessage(parse(''))
  expect(message).toBeTruthy()
  expect(message).not.toBe('No máximo 5000 caracteres.')
})

test('criterion 9 - the limits of a text field are read from its schema, through nullish', () => {
  expect(lengthLimitsOf(createPostRequestSchema.shape.title)).toEqual({ min: 3, max: 150 })
  expect(lengthLimitsOf(createPostRequestSchema.shape.body)).toEqual({ max: 10000 })
  expect(lengthLimitsOf(createCommentRequestSchema.shape.body)).toEqual({ min: 1, max: 5000 })
})

test('criterion 2 - the sentence of one field is not used for another field', () => {
  const result = z.safeParse(
    z.object({ a: z.string().check(z.maxLength(1)), b: z.string().check(z.maxLength(1)) }),
    { a: 'xx', b: 'yy' },
    { error: sentencesOf({ a: { too_big: 'só a' } }) },
  )
  const byField = Object.fromEntries(
    result.error?.issues.map((issue) => [issue.path[0], issue.message]) ?? [],
  )
  expect(byField.a).toBe('só a')
  expect(byField.b).not.toBe('só a')
})
