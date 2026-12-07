import { parseAsString, parseAsStringLiteral, useQueryStates } from 'nuqs'
import { useFeed } from '../api/feed'
import { useListCategories } from '../api/generated/hooks/useListCategories'
import { Loading } from '../components/Loading'
import { PostCard } from '../components/PostCard'
import { QueryState } from '../components/QueryState'
import { Button } from '../components/ui/button'
import { useNearEnd } from '../components/useNearEnd'
import { cn } from '../lib/cn'
import { categoryOfSlug, FEED_SORTS, SORT_LABELS } from '../lib/feedParams'

const choiceParsers = { cat: parseAsString, sort: parseAsStringLiteral(FEED_SORTS).withDefault('new') }

export function Feed() {
  const [{ cat, sort }, setChoice] = useQueryStates(choiceParsers)
  const categories = useListCategories().data ?? []
  const category = categoryOfSlug(categories, cat)
  const feed = useFeed({ categoryId: category?.id, sort })
  const { hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = feed
  const loadMore = () => {
    if (hasNextPage && !isFetchingNextPage && !isFetchNextPageError) void fetchNextPage()
  }
  const endRef = useNearEnd(loadMore)

  return (
    <>
      <title>Início · Fórum</title>
      <h1 className="sr-only">Início</h1>
      <div className="flex flex-col gap-4.5">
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
                onClick={() => void setChoice({ cat: item.slug })}
              >
                {item.name}
              </Button>
            )
          })}
        </fieldset>

        <fieldset className="m-0 flex min-w-0 border border-border bg-card p-0 shadow-2">
          <legend className="sr-only">Ordem</legend>
          {FEED_SORTS.map((value, index) => (
            <button
              key={value}
              type="button"
              aria-pressed={sort === value}
              onClick={() => void setChoice({ sort: value })}
              className={cn(
                'h-11 flex-1 cursor-pointer text-sm font-semibold',
                index > 0 && 'border-l border-border',
                sort === value ? 'bg-selected text-selected-foreground' : 'text-foreground',
              )}
            >
              {SORT_LABELS[value]}
            </button>
          ))}
        </fieldset>

        <QueryState
          query={feed}
          isEmpty={(data) => data.pages[0]?.items.length === 0}
          emptyMessage={
            <>
              Nada por aqui.
              <br />
              Comece a conversa.
            </>
          }
        >
          {(data) => (
            <>
              {data.pages
                .flatMap((page) => page.items)
                .map((post) => (
                  <PostCard
                    key={post.id}
                    post={post}
                    category={categories.find((c) => c.id === post.categoryId)}
                  />
                ))}
              {isFetchNextPageError && (
                <div role="alert" className="flex flex-col gap-3 border border-border bg-card p-4 shadow-2">
                  <p>Não foi possível carregar mais posts.</p>
                  <Button className="self-start" onClick={() => void fetchNextPage()}>
                    Tentar novamente
                  </Button>
                </div>
              )}
              {isFetchingNextPage && <Loading />}
              {hasNextPage && <div ref={endRef} aria-hidden="true" className="h-px" />}
            </>
          )}
        </QueryState>
      </div>
    </>
  )
}
