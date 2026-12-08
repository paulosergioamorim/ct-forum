import { Link } from 'react-router'
import type { SearchResult } from '@/api/generated/types/SearchResult'
import { VoteUpIcon } from '@/components/ui/icons'
import { categoryTone } from '@/features/feed'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'

type Props = { result: SearchResult; category?: { name: string; slug: string } }

/** A hit of the search, as the prototype's `Busca` draws it, without excerpt or comment count (AD-077). */
export function SearchResultCard({ result, category }: Props) {
  const nickname = result.author?.nickname ?? 'usuário removido'
  return (
    <Link
      to={`/posts/${result.id}`}
      className="flex flex-col border-2 border-foreground bg-card text-foreground no-underline shadow-2"
    >
      <div
        className={cn(
          'flex items-center gap-2 border-b border-border px-3 py-2 font-mono text-xs text-cat-foreground',
          category ? categoryTone(category.slug) : 'bg-cat-5',
        )}
      >
        <span className="flex-1 truncate font-bold tracking-wide uppercase">{category?.name}</span>
        <span className="truncate">
          @{nickname} · {relativeTime(result.createdAt)}
        </span>
      </div>
      <div className="flex flex-col gap-1.5 px-3.5 py-3">
        <h2 className="text-[19px] leading-tight font-semibold tracking-tight">{result.title}</h2>
        <div className="flex items-center gap-1 font-mono text-xs font-bold">
          <VoteUpIcon size={12} />
          {result.score}
        </div>
      </div>
    </Link>
  )
}
