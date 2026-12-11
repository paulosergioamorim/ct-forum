import { zodResolver } from '@hookform/resolvers/zod'
import * as z from 'zod/mini'
import type { MeResponse } from '@/api/generated/types/MeResponse'
import type { UpdateMeRequest } from '@/api/generated/types/UpdateMeRequest'
import { updateMeRequestSchema } from '@/api/generated/zod/updateMeRequestSchema'
import { maxLengthOf, sentencesOf } from '@/lib/formMessages'
import { toProblem } from '@/lib/problem'

/** The form of "Seu perfil": the four fields `updateMe` takes (AD-081). */
const profileForm = z.pick(updateMeRequestSchema, { nickname: true, courseId: true, about: true, bio: true })

export type ProfileValues = z.infer<typeof profileForm>

export const ABOUT_MAX = maxLengthOf(profileForm.shape.about)
export const BIO_MAX = maxLengthOf(profileForm.shape.bio)

const nicknameSentence = 'Use 3 a 30 letras, números ou _ (validation_failed).'

const sentences = sentencesOf({
  nickname: { invalid_format: nicknameSentence, invalid_type: nicknameSentence },
  about: { too_big: (issue) => `O sobre você pode ter no máximo ${issue.maximum} caracteres.` },
  bio: { too_big: (issue) => `A bio pode ter no máximo ${issue.maximum} caracteres.` },
})

export const profileResolver = zodResolver(profileForm, { error: sentences })

/** What the form starts with: the profile as the API has it, an empty text for what is not filled. */
export function valuesOf(me: Pick<MeResponse, 'nickname' | 'courseId' | 'about' | 'bio'>): ProfileValues {
  return { nickname: me.nickname, courseId: me.courseId, about: me.about ?? '', bio: me.bio ?? '' }
}

/** The body of `updateMe`: an empty text clears the field, as the API reads it (AD-013). */
export function toRequest(values: ProfileValues): UpdateMeRequest {
  const request: UpdateMeRequest = { about: values.about ?? '', bio: values.bio ?? '' }
  if (values.nickname) request.nickname = values.nickname
  if (values.courseId) request.courseId = values.courseId
  return request
}

export type Refusal = { field: 'nickname' | 'bio' | null; sentence: string }

/** What a refused `updateMe` says, and the field it is about (a sentence under one input stays there, AD-082). */
export function refusalOf(error: unknown): Refusal {
  const problem = toProblem(error)
  if (problem.code === 'nickname_taken') {
    return { field: 'nickname', sentence: 'Esse apelido já está em uso (nickname_taken).' }
  }
  if (problem.code === 'html_not_allowed') return { field: 'bio', sentence: 'A bio não aceita HTML.' }
  if (problem.code === 'image_not_allowed') return { field: 'bio', sentence: 'A bio não aceita imagens.' }
  if (problem.status === 403) return { field: null, sentence: 'Você não pode alterar o perfil agora.' }
  if (problem.status === 400) return { field: null, sentence: problem.errors?.[0]?.detail ?? problem.detail }
  return { field: null, sentence: problem.detail }
}
