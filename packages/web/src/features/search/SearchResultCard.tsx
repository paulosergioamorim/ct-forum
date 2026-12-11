import { Link } from 'react-router'
import type { SearchResult } from '@/api/generated/types/SearchResult'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { VoteUpIcon } from '@/components/ui/icons'
import { categoryTone } from '@/features/feed'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'

type Props = { result: SearchResult; category?: { name: string; slug: string } }

/** A hit of the search, as the prototype's `Busca` draws it, without excerpt or comment count (AD-077). */
export function SearchResultCard({ result, category }: Props) {
  const nickname = result.author?.nickname ?? 'usuário removido'
  return (
    <article className="relative flex flex-col border-2 border-foreground bg-card text-foreground shadow-2">
      <div
        className={cn(
          'flex items-center gap-2 border-b border-border px-3 py-2 font-mono text-xs text-cat-foreground',
          category ? categoryTone(category.slug) : 'bg-cat-5',
        )}
      >
        <span className="flex-1 truncate font-bold tracking-wide uppercase">{category?.name}</span>
        <span className="relative z-10 flex items-center gap-1.5 truncate">
          <AuthorLink author={result.author} className="flex items-center gap-1.5">
            <Avatar
              nickname={nickname}
              avatarUrl={result.author?.avatarUrl}
              className="size-5 border border-cat-foreground bg-cat-surface text-[11px] font-semibold"
            />
            @{nickname}
          </AuthorLink>
          · {relativeTime(result.createdAt)}
        </span>
      </div>
      <div className="flex flex-col gap-1.5 px-3.5 py-3">
        <h2 className="text-[19px] leading-tight font-semibold tracking-tight">
          <Link
            to={`/posts/${result.id}`}
            className="text-foreground no-underline after:absolute after:inset-0"
          >
            {result.title}
          </Link>
        </h2>
        <div className="flex items-center gap-1 font-mono text-xs font-bold">
          <VoteUpIcon size={12} />
          {result.score}
        </div>
      </div>
    </article>
  )
}
