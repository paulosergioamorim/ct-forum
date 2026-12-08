import { zodResolver } from '@hookform/resolvers/zod'
import type { Resolver } from 'react-hook-form'
import * as z from 'zod/mini'
import { updateCommentRequestSchema } from '@/api/generated/zod/updateCommentRequestSchema'
import { updatePostRequestSchema } from '@/api/generated/zod/updatePostRequestSchema'
import { lengthLimitsOf, sentencesOf } from '@/lib/formMessages'

// The forms of "Editar" are the generated bodies of `updatePost` and `updateComment` (AD-081).
const postForm = z.pick(updatePostRequestSchema, { title: true, body: true })
const commentForm = z.pick(updateCommentRequestSchema, { body: true })

export type PostValues = z.infer<typeof postForm>
export type CommentValues = z.infer<typeof commentForm>

const titleLimits = lengthLimitsOf(postForm.shape.title)
const titleSentence = `O título precisa ter de ${titleLimits.min} a ${titleLimits.max} caracteres.`
const tooLong = (issue: { maximum?: unknown }) => `No máximo ${issue.maximum} caracteres.`

const postSentences = sentencesOf({
  title: { too_small: titleSentence, too_big: titleSentence },
  body: { too_big: tooLong },
})
const commentSentences = sentencesOf({ body: { too_big: tooLong } })

const resolvePost = zodResolver(postForm, { error: postSentences })

/** Reads the title without the blanks around it, as it is sent. */
export const postResolver: Resolver<PostValues> = (values, context, options) =>
  resolvePost({ ...values, title: values.title?.trim() }, context, options)

export const commentResolver: Resolver<CommentValues> = zodResolver(commentForm, {
  error: commentSentences,
})
