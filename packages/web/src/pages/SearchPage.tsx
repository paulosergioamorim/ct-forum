import { parseAsString, useQueryStates } from 'nuqs'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { Button, buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { categoryOfSlug } from '@/features/feed'
import {
  INVALID_LENGTH_SENTENCE,
  nextPageErrorMessage,
  QUERY_MAX,
  queryOfSubmit,
  SearchResultCard,
  searchErrorMessage,
  searchStateOf,
  useSearch,
} from '@/features/search'
import { ThemeToggle } from '@/features/theme'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'

const params = { q: parseAsString, cat: parseAsString }
const fieldClass =
  'h-11 min-w-0 flex-1 border-2 border-foreground bg-background px-3 text-[17px] font-semibold text-foreground placeholder:text-muted-foreground'
const hintClass = 'flex flex-col gap-3 border border-dashed border-foreground bg-card px-4 py-5'

export function SearchPage() {
  const [{ q, cat }, setParams] = useQueryStates(params)
  const categories = useListCategories().data ?? []
  const category = categoryOfSlug(categories, cat)
  const state = searchStateOf(q)
  // the field follows `?q=` (the URL is the source), so Back and a link show the text of that search
  const { register, handleSubmit } = useForm<{ q: string }>({ values: { q: q ?? '' } })
  const submit = handleSubmit((typed) =>
    setParams({ q: queryOfSubmit(typed.q) }, { history: 'push' }).then(() => undefined),
  )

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
              id="q"
              type="search"
              {...register('q')}
              maxLength={QUERY_MAX}
              placeholder="Buscar posts…"
              className={fieldClass}
            />
            <div className="lg:hidden">
              <ThemeToggle />
            </div>
          </form>
        </search>
        <fieldset className="m-0 -mx-4 flex min-w-0 gap-2.5 overflow-x-auto border-0 px-4 pt-0 pb-1.5 lg:mx-0 lg:px-0">
          <legend className="sr-only">Categorias</legend>
          {[{ slug: null, name: 'Todas' }, ...categories].map((item) => {
            const on = (item.slug ?? null) === (category?.slug ?? null)
            return (
              <Button
                key={item.slug ?? 'todas'}
                aria-pressed={on}
                variant={on ? 'primary' : 'default'}
                className={cn('shrink-0', on && 'shadow-none')}
                onClick={() => void setParams({ cat: item.slug })}
              >
                {item.name}
              </Button>
            )
          })}
        </fieldset>
        <SearchBody state={state} category={category} />
      </div>
    </>
  )
}

type Category = { id: string; name: string }

function SearchBody({ state, category }: { state: ReturnType<typeof searchStateOf>; category?: Category }) {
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
  return <Results q={state.q} category={category} />
}

function Results({ q, category }: { q: string; category?: Category }) {
  const categories = useListCategories().data ?? []
  const search = useSearch({ q, categoryId: category?.id })
  const { hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = search
  const loadMore = () => {
    if (hasNextPage && !isFetchingNextPage && !isFetchNextPageError) void fetchNextPage()
  }
  const endRef = useNearEnd(loadMore)
  // a failed later page leaves the cards on screen; only a failed first page replaces them with the error
  const firstPage = {
    data: search.data,
    error: isFetchNextPageError ? null : search.error,
    isPending: search.isPending,
    refetch: search.refetch,
  }

  return (
    <QueryState query={firstPage} errorMessage={searchErrorMessage}>
      {(data) =>
        data.pages[0]?.items.length === 0 ? (
          <div role="status" className={hintClass}>
            <div className="text-xl font-semibold tracking-tight">Nada encontrado</div>
            <p className="font-mono text-[13px] leading-snug text-muted-foreground">
              {category
                ? `Nenhum post para “${q}” em ${category.name}. Tente outra categoria.`
                : `Nenhum post para “${q}”.`}
            </p>
          </div>
        ) : (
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
            {isFetchNextPageError && (
              <div role="alert" className="flex flex-col gap-3 border border-border bg-card p-4 shadow-2">
                <p>{nextPageErrorMessage(search.error)}</p>
                <Button className="self-start" onClick={() => void fetchNextPage()}>
                  Tentar novamente
                </Button>
              </div>
            )}
            {isFetchingNextPage && <Loading />}
            {hasNextPage && <div ref={endRef} aria-hidden="true" className="h-px" />}
          </>
        )
      }
    </QueryState>
  )
}
