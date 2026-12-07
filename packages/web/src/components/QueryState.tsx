import type { ReactNode } from 'react'
import { toProblem } from '../lib/problem'
import { Button } from './ui/button'

type Query<T> = { data: T | undefined; error: unknown; isPending: boolean; refetch: () => unknown }

/** Loading, error (with the answer's `detail` and a retry) and the content, the same on every page. */
export function QueryState<T>({ query, children }: { query: Query<T>; children: (data: T) => ReactNode }) {
  if (query.error) {
    return (
      <div role="alert" className="mt-4 flex flex-col gap-3 border border-border bg-card p-4 shadow-2">
        <p>{toProblem(query.error).detail}</p>
        <Button className="self-start" onClick={() => void query.refetch()}>
          Tentar novamente
        </Button>
      </div>
    )
  }
  if (query.isPending || query.data === undefined) return <p className="mt-4 font-mono">Carregando…</p>
  return <>{children(query.data)}</>
}
