import { zodResolver } from '@hookform/resolvers/zod'
import type { Resolver } from 'react-hook-form'
import * as z from 'zod/mini'
import type { CreatePostRequest } from '@/api/generated/types/CreatePostRequest'
import { createPostRequestSchema } from '@/api/generated/zod/createPostRequestSchema'
import { createPostPathCategoryIdSchema } from '@/api/generated/zod/createPostSchema'
import { lengthLimitsOf, maxLengthOf, sentencesOf } from '@/lib/formMessages'
import { toProblem } from '@/lib/problem'

/** The form of "Novo post": the category of the path and the title and text of the body (AD-081). */
const newPostForm = z.extend(z.pick(createPostRequestSchema, { title: true, body: true }), {
  categoryId: createPostPathCategoryIdSchema,
})

export type NewPostValues = z.infer<typeof newPostForm>

const titleLimits = lengthLimitsOf(newPostForm.shape.title)
export const TITLE_MAX = maxLengthOf(newPostForm.shape.title)
export const BODY_MAX = maxLengthOf(newPostForm.shape.body)

const titleSentence = `O título precisa de ${titleLimits.min} a ${titleLimits.max} caracteres.`
const chooseCategory = 'Escolha uma categoria.'

const sentences = sentencesOf({
  categoryId: { invalid_type: chooseCategory, invalid_format: chooseCategory },
  title: { too_small: titleSentence, too_big: titleSentence, invalid_type: titleSentence },
  body: { too_big: (issue) => `O texto pode ter no máximo ${issue.maximum} caracteres.` },
})

const resolveNewPost = zodResolver(newPostForm, { error: sentences })

/** Reads the title without the blanks around it, as it is sent; the field keeps what was typed. */
export const newPostResolver: Resolver<NewPostValues> = (values, context, options) =>
  resolveNewPost({ ...values, title: values.title.trim() }, context, options)

/** The body of `createPost`: trimmed title, and no `body` when the text is blank. */
export function toRequest(draft: NewPostValues, attachmentIds: string[]): CreatePostRequest {
  const request: CreatePostRequest = { title: draft.title.trim() }
  if (draft.body && draft.body.trim() !== '') request.body = draft.body
  if (attachmentIds.length > 0) request.attachmentIds = attachmentIds
  return request
}

type Viewer = { roles: readonly string[]; courseId: string | null }

/**
 * A closed category (`allowedCourseIds` not empty) refuses a STUDENT whose course is not listed;
 * staff skip the check, as in the API (AD-073).
 */
export function canUse(category: { allowedCourseIds: readonly string[] }, viewer: Viewer): boolean {
  if (category.allowedCourseIds.length === 0) return true
  if (viewer.roles.includes('MODERATOR') || viewer.roles.includes('ADMIN')) return true
  return viewer.courseId !== null && category.allowedCourseIds.includes(viewer.courseId)
}

/** The form holds something worth asking about before it is thrown away. */
export function isDirty(draft: Pick<NewPostValues, 'title' | 'body'>, fileCount: number): boolean {
  return draft.title.trim() !== '' || (draft.body ?? '').trim() !== '' || fileCount > 0
}

/** The sentence shown above "Publicar" for a refused `createPost`. */
export function postRefusal(error: unknown): string {
  const problem = toProblem(error)
  if (problem.status === 429) return 'Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos.'
  if (problem.status === 403 && problem.code === 'user_banned') return 'Você não pode publicar agora.'
  if (problem.status === 403 && problem.code === 'course_not_allowed')
    return 'Esta categoria não aceita posts do seu curso.'
  if (problem.status === 404 && problem.code === 'category_not_found')
    return 'Esta categoria não existe mais.'
  if (
    problem.status === 422 &&
    (problem.code === 'attachment_not_usable' || problem.code === 'attachment_limit_exceeded')
  )
    return 'Algum anexo não pode ser usado. Remova-o e tente de novo.'
  if (problem.status === 400) return problem.errors?.[0]?.detail ?? problem.detail
  return problem.detail
}
