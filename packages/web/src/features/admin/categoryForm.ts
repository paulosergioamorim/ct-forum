import { zodResolver } from '@hookform/resolvers/zod'
import * as z from 'zod/mini'
import type { CategoryResponse } from '@/api/generated/types/CategoryResponse'
import { createCategoryRequestSchema } from '@/api/generated/zod/createCategoryRequestSchema'
import { updateCategoryRequestSchema } from '@/api/generated/zod/updateCategoryRequestSchema'
import { lengthLimitsOf, sentencesOf } from '@/lib/formMessages'
import { trimmed } from './trimmed'

const { shape } = createCategoryRequestSchema

/** The form of a new category is the generated body of `createCategory` (AD-081). */
const newCategoryForm = z.extend(createCategoryRequestSchema, {
  name: trimmed(shape.name),
  description: trimmed(shape.description),
})

/** What the fields hold; what is sent is the schema's output. */
export type NewCategoryValues = z.input<typeof newCategoryForm>

const update = updateCategoryRequestSchema.shape

/** The form of an existing category is the generated body of `updateCategory`: the slug never changes. */
const categoryForm = z.extend(updateCategoryRequestSchema, {
  name: trimmed(update.name),
  description: trimmed(update.description),
})

export type CategoryValues = z.input<typeof categoryForm>

/** What the form starts with: the category as the API has it. */
export function valuesOf({ name, description, allowedCourseIds }: CategoryResponse): CategoryValues {
  return { name, description, allowedCourseIds }
}

export const nameLimits = lengthLimitsOf(shape.name)
const slugLimits = lengthLimitsOf(shape.slug)

const nameSentence = `O nome precisa de ${nameLimits.min} a ${nameLimits.max} caracteres.`
const slugSentence = `Slug: ${slugLimits.min} a ${slugLimits.max}, minúsculas, números e hífens (ex.: lab-fisica).`

const error = sentencesOf({
  name: { too_small: nameSentence, too_big: nameSentence },
  slug: { too_small: slugSentence, too_big: slugSentence, invalid_format: slugSentence },
  description: { too_big: (issue) => `A descrição tem no máximo ${issue.maximum} caracteres.` },
})

export const newCategoryResolver = zodResolver(newCategoryForm, { error })
export const categoryResolver = zodResolver(categoryForm, { error })
