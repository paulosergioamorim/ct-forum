import type { ComponentType, ReactNode } from 'react'
import { cn } from '@/lib/cn'
import { toProblem } from '@/lib/problem'
import { Button } from './button'
import { Loading } from './Loading'
import { boxClass } from './styles'

type Query<T> = { data: T | undefined; error: unknown; isPending: boolean; refetch: () => unknown }

type Props<T> = {
  query: Query<T>
  children: (data: T) => ReactNode
  /** A list answer with no items shows the empty state instead of `children`. */
  isEmpty?: (data: T) => boolean
  /** What the empty state says; defaults to "Nada por aqui.". */
  emptyMessage?: ReactNode
  /** What the error state says; defaults to the `detail` of the answer. */
  errorMessage?: (error: unknown) => string
  /** Wraps the loading and error states when the page has no layout of its own yet. */
  frame?: ComponentType<{ children: ReactNode }>
}

/** Loading, error (with the answer's `detail` and a retry), empty and the content, the same on every page. */
export function QueryState<T>({
  query,
  children,
  isEmpty,
  emptyMessage = 'Nada por aqui.',
  errorMessage = (error) => toProblem(error).detail,
  frame: Frame = Fragment,
}: Props<T>) {
  if (query.error) {
    return (
      <Frame>
        <div role="alert" className={cn(boxClass, 'flex flex-col gap-3 p-4 text-sm')}>
          <p>{errorMessage(query.error)}</p>
          <Button className="self-start" onClick={() => void query.refetch()}>
            Tentar novamente
          </Button>
        </div>
      </Frame>
    )
  }
  if (query.isPending || query.data === undefined) {
    return (
      <Frame>
        <Loading />
      </Frame>
    )
  }
  if (isEmpty?.(query.data)) {
    return (
      <div className={cn(boxClass, 'px-4 py-12 text-center text-base font-semibold')}>{emptyMessage}</div>
    )
  }
  return <>{children(query.data)}</>
}

function Fragment({ children }: { children: ReactNode }) {
  return <>{children}</>
}
