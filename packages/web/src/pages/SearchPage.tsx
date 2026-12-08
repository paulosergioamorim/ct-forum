import { parseAsString, useQueryStates } from 'nuqs'
import type { SubmitEvent } from 'react'
import { Link } from 'react-router'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { QueryState } from '@/components/ui/QueryState'
import {
  INVALID_LENGTH_SENTENCE,
  queryOfSubmit,
  SearchResultCard,
  searchStateOf,
  useSearch,
} from '@/features/search'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'

const params = { q: parseAsString }
const fieldClass =
  'h-11 min-w-0 flex-1 border-2 border-foreground bg-background px-3 text-[17px] font-semibold text-foreground placeholder:text-muted-foreground'
const hintClass = 'flex flex-col gap-3 border border-dashed border-foreground bg-card px-4 py-5'

export function SearchPage() {
  const [{ q }, setParams] = useQueryStates(params)
  const state = searchStateOf(q)

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault()
    const typed = new FormData(event.currentTarget).get('q')
    void setParams({ q: queryOfSubmit(String(typed ?? '')) }, { history: 'push' })
  }

  return (
    <>
      <title>Buscar · Fórum</title>
      <div className="flex flex-1 flex-col gap-4.5">
        <search className="sticky top-0 z-10 -mx-4 -mt-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:border-0 lg:bg-transparent lg:p-0">
          <form onSubmit={submit} className="contents">
            <Link
              to="/"
              aria-label="Voltar ao feed"
              className={cn(buttonVariants({ size: 'icon' }), 'no-underline lg:hidden')}
            >
              <ArrowLeftIcon />
            </Link>
            <label htmlFor="q" className="sr-only">
              Buscar posts
            </label>
            <input
              key={q}
              id="q"
              name="q"
              type="search"
              defaultValue={q ?? ''}
              maxLength={100}
              placeholder="Buscar posts…"
              className={fieldClass}
            />
            <div className="lg:hidden">
              <ThemeToggle />
            </div>
          </form>
        </search>
        <SearchBody state={state} />
      </div>
    </>
  )
}

function SearchBody({ state }: { state: ReturnType<typeof searchStateOf> }) {
  if (state.kind === 'initial') {
    return (
      <div role="status" className={hintClass}>
        <div className="text-xl font-semibold tracking-tight">O que você procura?</div>
        <p className="font-mono text-[13px] leading-snug text-muted-foreground">
          Busque em títulos e textos de posts publicados. Posts apagados ou removidos não aparecem.
        </p>
      </div>
    )
  }
  if (state.kind === 'invalid') {
    return (
      <div role="status" className={hintClass}>
        <div className="text-xl font-semibold tracking-tight">{state.title}</div>
        <p className="font-mono text-[13px] leading-snug text-muted-foreground">{INVALID_LENGTH_SENTENCE}</p>
      </div>
    )
  }
  return <Results q={state.q} />
}

function Results({ q }: { q: string }) {
  const categories = useListCategories().data ?? []
  const search = useSearch({ q })

  return (
    <QueryState
      query={search}
      isEmpty={(data) => data.pages[0]?.items.length === 0}
      emptyMessage={
        <>
          Nada encontrado
          <br />
          Nenhum post para “{q}”.
        </>
      }
    >
      {(data) => (
        <>
          <p className="font-mono text-xs text-muted-foreground">mais relevantes primeiro</p>
          {data.pages
            .flatMap((page) => page.items)
            .map((result) => (
              <SearchResultCard
                key={result.id}
                result={result}
                category={categories.find((c) => c.id === result.categoryId)}
              />
            ))}
        </>
      )}
    </QueryState>
  )
}
