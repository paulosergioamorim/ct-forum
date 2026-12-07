import type { CreatePostRequest } from '@/api/generated/types/CreatePostRequest'
import { toProblem } from '@/lib/problem'

export const TITLE_MIN = 3
export const TITLE_MAX = 150
export const BODY_MAX = 10000

export type Draft = { categoryId: string | null; title: string; body: string }
export type Errors = { category?: string; title?: string; body?: string }

/** The sentences that stop a post before it is sent; an empty object means it can go. */
export function validatePost({ categoryId, title, body }: Draft): Errors {
  const errors: Errors = {}
  const length = title.trim().length
  if (!categoryId) errors.category = 'Escolha uma categoria.'
  if (length < TITLE_MIN || length > TITLE_MAX) errors.title = 'O título precisa de 3 a 150 caracteres.'
  if (body.length > BODY_MAX) errors.body = 'O texto pode ter no máximo 10000 caracteres.'
  return errors
}

/** The body of `createPost`: trimmed title, and no `body` when the text is blank. */
export function toRequest(draft: Draft & { categoryId: string }, attachmentIds: string[]): CreatePostRequest {
  const request: CreatePostRequest = { title: draft.title.trim() }
  if (draft.body.trim() !== '') request.body = draft.body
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
export function isDirty(draft: Draft, fileCount: number): boolean {
  return draft.title.trim() !== '' || draft.body.trim() !== '' || fileCount > 0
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
