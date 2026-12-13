import { expect, test } from 'vitest'
import { courseResolver } from './courseForm'

async function read(name: string) {
  const options = { fields: {}, shouldUseNativeValidation: false }
  const result = await courseResolver({ name }, undefined, options)
  return { sent: result.values, message: result.errors.name?.message }
}

const EMPTY = 'O nome do curso não pode ficar vazio.'
const LENGTH = 'O nome do curso precisa de 3 a 80 caracteres.'

test.each(['', '   '])('criterion 8 - "%s" is refused as empty', async (name) => {
  expect((await read(name)).message).toBe(EMPTY)
})

test.each(['ab', ' ab ', 'x'.repeat(81)])('criterion 9 - "%s" is refused by its length', async (name) => {
  expect((await read(name)).message).toBe(LENGTH)
})

test.each(['abc', 'x'.repeat(80), `  ${'x'.repeat(80)}  `])(
  'criterion 9 - "%s" is accepted',
  async (name) => {
    expect((await read(name)).message).toBeUndefined()
  },
)

test('criterion 8 - the name is sent without the blanks around it', async () => {
  expect((await read('  Física  ')).sent).toEqual({ name: 'Física' })
})
