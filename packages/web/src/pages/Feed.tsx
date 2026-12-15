import { parseAsString, parseAsStringLiteral, useQueryStates } from 'nuqs'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { Button } from '@/components/ui/button'
import { FilterRow, Tabs } from '@/components/ui/ChoiceBar'
import { EnterItem } from '@/components/ui/EnterItem'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, listClass } from '@/components/ui/styles'
import { categoryOfSlug, FEED_SORTS, PostCard, SORT_LABELS, useFeed } from '@/features/feed'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'
import { firstPageOf } from '@/lib/firstPage'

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
      <div className="flex flex-col gap-3">
        <FilterRow
          legend="Categorias"
          options={[
            { value: null, label: 'Todas' },
            ...categories.map(({ slug, name }) => ({ value: slug, label: name })),
          ]}
          chosen={category?.slug ?? null}
          onChoose={(slug) => void setChoice({ cat: slug })}
        />
        <Tabs
          legend="Ordem"
          options={FEED_SORTS.map((value) => ({ value, label: SORT_LABELS[value] }))}
          chosen={sort}
          onChoose={(value) => void setChoice({ sort: value })}
          className="border-b border-border"
        />

        <QueryState
          query={firstPageOf(feed)}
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
              <div key={`${category?.id}-${sort}`} className={listClass}>
                {data.pages.flatMap((page) =>
                  page.items.map((post, index) => (
                    <EnterItem key={post.id} index={index}>
                      <PostCard post={post} category={categories.find((c) => c.id === post.categoryId)} />
                    </EnterItem>
                  )),
                )}
              </div>
              {isFetchNextPageError && (
                <div role="alert" className={cn(boxClass, 'flex flex-col gap-3 p-4 text-sm')}>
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
