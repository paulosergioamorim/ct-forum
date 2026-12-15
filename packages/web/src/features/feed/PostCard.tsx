import { Link, useLocation } from 'react-router'
import type { PostSummary } from '@/api/generated/types/PostSummary'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { buttonVariants } from '@/components/ui/button'
import { CategoryLabel } from '@/components/ui/CategoryLabel'
import { CommentIcon, PaperclipIcon } from '@/components/ui/icons'
import { VoteBox } from '@/features/votes'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'
import { attachmentsLabel, categoryTone, commentsLabel } from './feedParams'

type Props = { post: PostSummary; category?: { name: string; slug: string } }

/** A post of the Feed: a row of the list. */
export function PostCard({ post, category }: Props) {
  const nickname = post.author?.nickname
  const href = `/posts/${post.id}`
  const state = { from: useLocation().search }
  return (
    <article className="flex gap-3 px-4 py-4 text-sm hover:bg-muted">
      <AuthorLink author={post.author} tabIndex={-1} aria-hidden="true" className="flex-none self-start">
        <Avatar nickname={nickname} avatarUrl={post.author?.avatarUrl} className="size-8 text-sm" />
      </AuthorLink>
      <div className="flex min-w-0 flex-1 flex-col gap-2">
        <div className="flex min-h-8 flex-wrap items-center gap-x-2 gap-y-1 text-[13px] text-muted-foreground">
          <AuthorLink author={post.author} className="truncate font-semibold text-foreground">
            @{nickname ?? 'usuário removido'}
          </AuthorLink>
          <span>{relativeTime(post.createdAt)}</span>
          {category && <CategoryLabel name={category.name} tone={categoryTone(category.slug)} />}
        </div>
        <Link
          to={href}
          state={state}
          className="group flex flex-col gap-1 rounded-sm text-foreground no-underline"
        >
          <h2 className="text-base leading-snug font-semibold text-pretty wrap-anywhere group-hover:text-accent">
            {post.title}
          </h2>
          {post.preview && (
            <p className="line-clamp-3 max-w-[75ch] leading-normal wrap-anywhere text-muted-foreground">
              {post.preview}
            </p>
          )}
        </Link>
        <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-muted-foreground">
          {post.status === 'ACTIVE' && (
            <VoteBox kind="post" id={post.id} score={post.score} myVote={post.myVote} />
          )}
          <Link
            to={href}
            state={state}
            aria-label={commentsLabel(post.commentCount)}
            className={cn(buttonVariants({ variant: 'ghost' }), 'px-3 tabular-nums dense:px-2')}
          >
            <CommentIcon />
            {post.commentCount}
          </Link>
          {post.attachmentCount > 0 && (
            <span className="flex items-center gap-1.5 text-[13px]">
              <PaperclipIcon />
              {attachmentsLabel(post.attachmentCount)}
            </span>
          )}
        </div>
      </div>
    </article>
  )
}
