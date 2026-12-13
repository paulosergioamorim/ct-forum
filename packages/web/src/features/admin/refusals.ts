import { toProblem } from '@/lib/problem'
import { rateLimitMessage } from '@/lib/rateLimit'

const SENTENCES: Partial<Record<string, string>> = {
  deletion_not_requested: 'Não há pedido de exclusão para este usuário (deletion_not_requested).',
  deletion_not_erased: 'A conta ainda não foi apagada na API (deletion_not_erased).',
  course_name_taken: 'Já existe um curso com esse nome (course_name_taken).',
  category_name_taken: 'Já existe uma categoria com esse nome ou slug (category_name_taken).',
  category_slug_taken: 'Já existe uma categoria com esse nome ou slug (category_slug_taken).',
}

/** The toast of a refused write of the admin area. */
export function refusalSentence(error: unknown): string {
  const problem = toProblem(error)
  const known = SENTENCES[problem.code]
  return known ?? rateLimitMessage(error, 'Muitas alterações.') ?? problem.detail
}
