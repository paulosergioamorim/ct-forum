import { zodResolver } from '@hookform/resolvers/zod'
import type { Resolver } from 'react-hook-form'
import type * as z from 'zod/mini'
import { reasonRequestSchema } from '@/api/generated/zod/reasonRequestSchema'
import { lengthLimitsOf, sentencesOf } from '@/lib/formMessages'

/** The reason of a removal is the generated body of `removePost` and `removeComment` (AD-081). */
export type ReasonValues = z.infer<typeof reasonRequestSchema>

const limits = lengthLimitsOf(reasonRequestSchema.shape.reason)
export const REASON_ERROR = `Informe um motivo com ${limits.min} a ${limits.max} caracteres.`

export const REASON_PLACEHOLDER = `${limits.min} a ${limits.max} caracteres. Fica no registro da moderação.`

const resolveReason = zodResolver(reasonRequestSchema, {
  error: sentencesOf({
    reason: { too_small: REASON_ERROR, too_big: REASON_ERROR, invalid_type: REASON_ERROR },
  }),
})

/** Reads the reason without the blanks around it, as it is sent. */
export const reasonResolver: Resolver<ReasonValues> = (values, context, options) =>
  resolveReason({ reason: values.reason.trim() }, context, options)
