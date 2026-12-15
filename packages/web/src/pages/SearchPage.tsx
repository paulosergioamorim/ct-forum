import { parseAsString, useQueryStates } from 'nuqs'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { Button, buttonVariants } from '@/components/ui/button'
import { FilterRow } from '@/components/ui/ChoiceBar'
import { EnterItem } from '@/components/ui/EnterItem'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, emptyClass, fieldClass, listClass, pageBarClass } from '@/components/ui/styles'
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
      <div className="flex flex-1 flex-col gap-3">
        <search className={pageBarClass}>
          <form onSubmit={submit} className="contents">
            <Link
              to="/"
              aria-label="Voltar ao feed"
              className={cn(buttonVariants({ size: 'icon' }), 'no-underline md:hidden')}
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
              className={cn(fieldClass, 'h-11 min-w-0 flex-1 dense:h-9')}
            />
            <div className="md:hidden">
              <ThemeToggle />
            </div>
          </form>
        </search>
        <FilterRow
          legend="Categorias"
          options={[
            { value: null, label: 'Todas' },
            ...categories.map(({ slug, name }) => ({ value: slug, label: name })),
          ]}
          chosen={category?.slug ?? null}
          onChoose={(slug) => void setParams({ cat: slug })}
        />
        <SearchBody state={state} category={category} />
      </div>
    </>
  )
}

type Category = { id: string; name: string }

function SearchBody({ state, category }: { state: ReturnType<typeof searchStateOf>; category?: Category }) {
  if (state.kind === 'initial') {
    return (
      <div role="status" className={emptyClass}>
        <div className="text-base font-semibold text-foreground">O que você procura?</div>
        <p className="max-w-[48ch]">
          Busque em títulos e textos de posts publicados. Posts apagados ou removidos não aparecem.
        </p>
      </div>
    )
  }
  if (state.kind === 'invalid') {
    return (
      <div role="status" className={emptyClass}>
        <div className="text-base font-semibold text-foreground">{state.title}</div>
        <p className="max-w-[48ch]">{INVALID_LENGTH_SENTENCE}</p>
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
          <div role="status" className={emptyClass}>
            <div className="text-base font-semibold text-foreground">Nada encontrado</div>
            <p className="max-w-[48ch]">
              {category
                ? `Nenhum post para “${q}” em ${category.name}. Tente outra categoria.`
                : `Nenhum post para “${q}”.`}
            </p>
          </div>
        ) : (
          <>
            <p className="text-[13px] text-muted-foreground">mais relevantes primeiro</p>
            <div key={`${q}-${category?.id}`} className={listClass}>
              {data.pages.flatMap((page) =>
                page.items.map((result, index) => (
                  <EnterItem key={result.id} index={index}>
                    <SearchResultCard
                      result={result}
                      category={categories.find((c) => c.id === result.categoryId)}
                    />
                  </EnterItem>
                )),
              )}
            </div>
            {isFetchNextPageError && (
              <div role="alert" className={cn(boxClass, 'flex flex-col gap-3 p-4 text-sm')}>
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
