import { Link } from 'react-router'
import type { SearchResult } from '@/api/generated/types/SearchResult'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { CategoryLabel } from '@/components/ui/CategoryLabel'
import { VoteUpIcon } from '@/components/ui/icons'
import { categoryTone } from '@/features/feed'
import { relativeTime } from '@/lib/relativeTime'

type Props = { result: SearchResult; category?: { name: string; slug: string } }

/** A hit of the search, without excerpt or comment count (AD-077). */
export function SearchResultCard({ result, category }: Props) {
  const nickname = result.author?.nickname ?? 'usuário removido'
  return (
    <article className="relative flex flex-col gap-1.5 px-4 py-3.5 text-sm hover:bg-muted">
      <h2 className="text-base leading-snug font-semibold text-pretty wrap-anywhere">
        <Link
          to={`/posts/${result.id}`}
          className="text-foreground no-underline after:absolute after:inset-0 hover:text-accent"
        >
          {result.title}
        </Link>
      </h2>
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-[13px] text-muted-foreground">
        {category && <CategoryLabel name={category.name} tone={categoryTone(category.slug)} />}
        <span className="relative z-10 flex min-w-0 items-center gap-1.5">
          <AuthorLink
            author={result.author}
            className="flex items-center gap-1.5 font-medium text-foreground"
          >
            <Avatar nickname={nickname} avatarUrl={result.author?.avatarUrl} className="size-5 text-[11px]" />
            @{nickname}
          </AuthorLink>
          · {relativeTime(result.createdAt)}
        </span>
        <span className="flex items-center gap-0.5 tabular-nums">
          <VoteUpIcon size={14} />
          {result.score}
        </span>
      </div>
    </article>
  )
}
