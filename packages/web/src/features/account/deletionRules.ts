import { zodResolver } from '@hookform/resolvers/zod'
import type * as z from 'zod/mini'
import { ResponseError } from '@/api/client'
import type { CreateDeletionRequest } from '@/api/generated/types/CreateDeletionRequest'
import { createDeletionRequestSchema } from '@/api/generated/zod/createDeletionRequestSchema'
import { toProblem } from '@/lib/problem'

export type DeletionValues = z.infer<typeof createDeletionRequestSchema>

export const deletionResolver = zodResolver(createDeletionRequestSchema)

/** The body of the request: the nickname as typed, without the spaces at its ends. */
export function toDeletionRequest(values: DeletionValues): CreateDeletionRequest {
  return { nickname: values.nickname.trim(), eraseContent: values.eraseContent ?? false }
}

/** The API answers 404 to "is there a request?" when there is none. */
export function isNotRequested(error: unknown): boolean {
  if (!ResponseError.is(error)) return false
  return toProblem(error).code === 'deletion_not_requested'
}

/** "13 de dezembro de 2026", on the calendar of the person reading. */
export function longDate(instant: string): string {
  return new Intl.DateTimeFormat('pt-BR', { dateStyle: 'long' }).format(new Date(instant))
}

export function scheduledSentence(eraseContent: boolean): string {
  const texts = eraseContent
    ? 'Textos e comentários serão apagados.'
    : 'Textos e comentários ficarão como “usuário removido”.'
  return `Até lá tudo funciona normalmente. ${texts}`
}

const SENTENCES: Partial<Record<string, string>> = {
  deletion_already_requested: 'A exclusão já foi pedida.',
  deletion_in_progress: 'A conta já está sendo apagada.',
  deletion_not_requested: 'Não há pedido de exclusão.',
}

/** The toast of a refused request or cancellation. */
export function deletionRefusal(error: unknown): string {
  const problem = toProblem(error)
  return SENTENCES[problem.code] ?? problem.detail
}
