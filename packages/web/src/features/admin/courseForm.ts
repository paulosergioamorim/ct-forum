import { zodResolver } from '@hookform/resolvers/zod'
import * as z from 'zod/mini'
import { courseRequestSchema } from '@/api/generated/zod/courseRequestSchema'
import { lengthLimitsOf, sentencesOf } from '@/lib/formMessages'
import { trimmed } from './trimmed'

/** The form of a course is the generated body of `createCourse` and `updateCourse` (AD-081). */
const courseForm = z.object({ name: trimmed(courseRequestSchema.shape.name) })

export type CourseValues = z.infer<typeof courseForm>

const limits = lengthLimitsOf(courseRequestSchema.shape.name)
const lengthSentence = `O nome do curso precisa de ${limits.min} a ${limits.max} caracteres.`

export const courseResolver = zodResolver(courseForm, {
  error: sentencesOf({
    name: {
      too_small: (issue) => (issue.input === '' ? 'O nome do curso não pode ficar vazio.' : lengthSentence),
      too_big: lengthSentence,
    },
  }),
})
