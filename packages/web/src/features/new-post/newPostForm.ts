import { zodResolver } from '@hookform/resolvers/zod'
import type { Resolver } from 'react-hook-form'
import * as z from 'zod/mini'
import type { CreatePostRequest } from '@/api/generated/types/CreatePostRequest'
import { createPostRequestSchema } from '@/api/generated/zod/createPostRequestSchema'
import { createPostPathCategoryIdSchema } from '@/api/generated/zod/createPostSchema'
import { updateAttachmentRequestSchema } from '@/api/generated/zod/updateAttachmentRequestSchema'
import { lengthLimitsOf, maxLengthOf, sentencesOf } from '@/lib/formMessages'
import { isPreviewable } from '@/lib/previewable'
import { toProblem } from '@/lib/problem'

/** The form of "Novo post": the category of the path, the title and text of the body, and what each image shows (AD-081). */
const newPostForm = z.extend(z.pick(createPostRequestSchema, { title: true, body: true }), {
  categoryId: createPostPathCategoryIdSchema,
  alts: z.optional(z.record(z.string(), updateAttachmentRequestSchema.shape.altText)),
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
  alts: { too_big: (issue) => `A descrição pode ter no máximo ${issue.maximum} caracteres.` },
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

/** The name of the field that holds what the image of a row shows. */
export const altFieldOf = (rowKey: number) => `alts.k${rowKey}` as const

/** Whether a file of this type is described by its author: the images the post page shows as a picture. */
export const takesDescription = isPreviewable

type Listed = { key: number; id?: string; type: string }

/** The images that are ready and have a description typed, as `describeAttachment` takes them. */
export function descriptionsOf(
  rows: readonly Listed[],
  alts: Record<string, string | null | undefined> | undefined,
): { id: string; altText: string }[] {
  return rows.flatMap((row) => {
    const altText = alts?.[`k${row.key}`]?.trim()
    return row.id && takesDescription(row.type) && altText ? [{ id: row.id, altText }] : []
  })
}

export const DESCRIPTION_FAILED = 'Não foi possível salvar a descrição das imagens. Tente publicar de novo.'
