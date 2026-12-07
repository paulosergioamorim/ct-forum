import { expect, test } from 'vitest'
import { attachmentsLabel, categoryOfSlug, categoryTone, commentsLabel, feedQuery } from './feedParams'

const categories = [
  { id: 'a', slug: 'calculo', name: 'Cálculo' },
  { id: 'b', slug: 'cantina', name: 'Cantina' },
]

test('a known slug selects its category, an unknown or missing one is "Todas"', () => {
  expect(categoryOfSlug(categories, 'cantina')?.id).toBe('b')
  expect(categoryOfSlug(categories, 'unknown')).toBeUndefined()
  expect(categoryOfSlug(categories, null)).toBeUndefined()
})

test('"Top" asks for sort=top and never sends a period, so the API default week applies', () => {
  const query = feedQuery({ sort: 'top' })
  expect(query.sort).toBe('top')
  expect('period' in query).toBe(false)
})

test('the query carries the category and the cursor of the next page', () => {
  expect(feedQuery({ categoryId: 'a', sort: 'new' }, 'xyz')).toEqual({
    categoryId: 'a',
    sort: 'new',
    cursor: 'xyz',
    limit: 20,
  })
})

test('counts are written in the singular for one', () => {
  expect(commentsLabel(1)).toBe('1 comentário')
  expect(commentsLabel(0)).toBe('0 comentários')
  expect(attachmentsLabel(1)).toBe('1 anexo')
  expect(attachmentsLabel(3)).toBe('3 anexos')
})

test('a category always gets the same tone', () => {
  expect(categoryTone('calculo')).toBe(categoryTone('calculo'))
  expect(categoryTone('calculo')).toMatch(/^bg-cat-[1-5]$/)
})
