import { expect, test } from 'vitest'
import { type NewCategoryValues, newCategoryResolver } from './categoryForm'

const valid: NewCategoryValues = { name: 'Cálculo', slug: 'calculo', description: '', allowedCourseIds: [] }

async function read(change: Partial<NewCategoryValues>) {
  const options = { fields: {}, shouldUseNativeValidation: false }
  const result = await newCategoryResolver({ ...valid, ...change }, undefined, options)
  return { sent: result.values, errors: result.errors }
}

const NAME = 'O nome precisa de 3 a 60 caracteres.'
const SLUG = 'Slug: 3 a 60, minúsculas, números e hífens (ex.: lab-fisica).'

test.each(['', 'ab', ' ab  ', 'x'.repeat(61)])('criterion 23 - the name "%s" is refused', async (name) => {
  expect((await read({ name })).errors.name?.message).toBe(NAME)
})

test.each(['abc', 'x'.repeat(60)])('criterion 23 - the name "%s" is accepted', async (name) => {
  expect((await read({ name })).errors).toEqual({})
})

test.each(['Lab', 'lab--fisica', '-lab', 'ab', 'x'.repeat(61)])(
  'criterion 24 - the slug "%s" is refused',
  async (slug) => {
    expect((await read({ slug })).errors.slug?.message).toBe(SLUG)
  },
)

test('criterion 24 - "lab-fisica" is accepted', async () => {
  expect((await read({ slug: 'lab-fisica' })).errors).toEqual({})
})

test('criterion 25 - a description over 300 characters is refused, blanks around it not counted', async () => {
  expect((await read({ description: 'x'.repeat(301) })).errors.description?.message).toBe(
    'A descrição tem no máximo 300 caracteres.',
  )
  expect((await read({ description: `  ${'x'.repeat(300)}  ` })).errors).toEqual({})
  expect((await read({ description: '' })).errors).toEqual({})
})
