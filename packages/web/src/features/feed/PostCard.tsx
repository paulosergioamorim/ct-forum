import { Link, useLocation } from 'react-router'
import type { PostSummary } from '@/api/generated/types/PostSummary'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { CommentIcon, PaperclipIcon } from '@/components/ui/icons'
import { VoteBox } from '@/features/votes'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'
import { attachmentsLabel, categoryTone, commentsLabel } from './feedParams'

type Props = { post: PostSummary; category?: { name: string; slug: string } }

/** A post of the Feed, as the prototype's `Main` draws it. */
export function PostCard({ post, category }: Props) {
  const nickname = post.author?.nickname
  const href = `/posts/${post.id}`
  const state = { from: useLocation().search }
  return (
    <article className="flex flex-col border border-border bg-card shadow-2">
      <div
        className={cn(
          'flex items-center gap-2.5 border-b border-border px-3.5 py-3 text-cat-foreground',
          category ? categoryTone(category.slug) : 'bg-cat-5',
        )}
      >
        <AuthorLink author={post.author} tabIndex={-1} aria-hidden="true">
          <Avatar
            nickname={nickname}
            avatarUrl={post.author?.avatarUrl}
            className="size-9 border border-cat-foreground bg-cat-surface text-base font-semibold"
          />
        </AuthorLink>
        <div className="min-w-0 flex-1 leading-tight">
          <div className="truncate font-mono text-sm font-bold">
            <AuthorLink author={post.author}>@{nickname ?? 'usuário removido'}</AuthorLink>
          </div>
          <div className="font-mono text-xs">{relativeTime(post.createdAt)}</div>
        </div>
        {category && (
          <span className="border border-cat-foreground bg-cat-surface px-2 py-0.5 font-mono text-xs font-bold tracking-wide uppercase">
            {category.name}
          </span>
        )}
      </div>
      <Link to={href} state={state} className="flex flex-col gap-2 p-3.5 text-foreground no-underline">
        <h2 className="text-[22px] leading-tight font-semibold tracking-tight">{post.title}</h2>
        {post.preview && (
          <p className="line-clamp-3 text-[15px] leading-snug font-medium text-muted-foreground">
            {post.preview}
          </p>
        )}
      </Link>
      <div className="flex items-center gap-2.5 px-3.5 pb-3.5">
        {post.status === 'ACTIVE' && (
          <VoteBox kind="post" id={post.id} score={post.score} myVote={post.myVote} />
        )}
        <Link
          to={href}
          state={state}
          aria-label={commentsLabel(post.commentCount)}
          className="inline-flex h-11 items-center gap-2 border-2 border-foreground bg-card px-3.5 text-[15px] font-semibold text-foreground no-underline active:translate-y-px"
        >
          <CommentIcon />
          {post.commentCount}
        </Link>
        <div className="flex-1" />
        {post.attachmentCount > 0 && (
          <span className="flex items-center gap-1.5 font-mono text-xs font-bold tracking-wide text-muted-foreground uppercase">
            <PaperclipIcon />
            {attachmentsLabel(post.attachmentCount)}
          </span>
        )}
      </div>
    </article>
  )
}
