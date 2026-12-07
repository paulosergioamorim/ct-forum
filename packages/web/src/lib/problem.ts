import { ResponseError } from '../api/client'
import type { ProblemDetail } from '../api/generated/types/ProblemDetail'

export type { ProblemDetail }

const NETWORK_DETAIL = 'Sem conexão com o servidor.'

function isProblemBody(data: unknown): data is ProblemDetail {
  if (typeof data !== 'object' || data === null) return false
  const body = data as Record<string, unknown>
  return typeof body.code === 'string' && typeof body.detail === 'string'
}

/**
 * Whatever a call threw, as the `ProblemDetail` the pages show. A body that is not a problem
 * (a proxy's 502, an HTML page) becomes `code` "unknown" with the real status; a call that never
 * got an answer becomes status 0.
 */
export function toProblem(error: unknown): ProblemDetail {
  if (ResponseError.is(error)) {
    if (isProblemBody(error.data)) return error.data
    return {
      status: error.status,
      title: error.statusText,
      code: 'unknown' as ProblemDetail['code'],
      detail: error.statusText || `Erro ${error.status}`,
    }
  }
  return { status: 0, title: 'Network', code: 'unknown' as ProblemDetail['code'], detail: NETWORK_DETAIL }
}
