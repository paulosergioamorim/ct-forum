import { useState } from 'react'
import type { CommentResponse } from '@/api/generated/types/CommentResponse'
import { Button } from '@/components/ui/button'
import { Markdown } from '@/components/ui/Markdown'
import { CommentEditor, OwnerMenu } from '@/features/edits'
import { categoryTone } from '@/features/feed'
import { canRemoveContent, ModeratorMenu } from '@/features/moderation'
import { ReportButton } from '@/features/reports'
import { VoteBox } from '@/features/votes'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'
import { badgesOf, canReply, indentLevel, placeholderOf } from './commentTree'

const INDENT = ['pl-0', 'pl-4', 'pl-8'] as const
const BAR = ['border-l-primary', 'border-l-destructive', 'border-l-highlight'] as const

type Props = {
  comment: CommentResponse
  postAuthorId?: string
  viewerId?: string
  viewerRoles?: readonly string[]
  /** Present while the post takes comments: "Responder" sets the reply target. */
  onReply?: (target: { id: string; nickname: string }) => void
}

/** One comment of the tree, as the prototype's `Post` draws it. */
export function CommentItem({ comment, postAuthorId, viewerId, viewerRoles, onReply }: Props) {
  const [editing, setEditing] = useState(false)
  const level = indentLevel(comment.depth)
  const { isPostAuthor, isMine } = badgesOf(comment.author, postAuthorId, viewerId)
  const nickname = comment.author?.nickname
  const placeholder = placeholderOf(comment.status)
  return (
    <div className={cn('flex', INDENT[level])} data-depth={comment.depth}>
      <div
        className={cn(
          'flex min-w-0 flex-1 flex-col gap-1.5 border border-l-4 border-border bg-card px-3 pt-2.5 pb-1 shadow-1',
          BAR[level],
        )}
      >
        <div className="flex flex-wrap items-center gap-2">
          <div
            aria-hidden="true"
            className={cn(
              'flex size-7 items-center justify-center border border-foreground text-[13px] font-semibold text-cat-foreground',
              categoryTone(nickname ?? '?'),
            )}
          >
            {(nickname ?? '?').charAt(0).toUpperCase()}
          </div>
          <span className="font-mono text-[13px] font-bold">@{nickname ?? 'usuário removido'}</span>
          {isPostAuthor && (
            <span className="border border-foreground bg-primary px-1.5 font-mono text-[11px] font-bold tracking-wide text-primary-foreground uppercase">
              autor
            </span>
          )}
          {isMine && (
            <span className="border border-foreground px-1.5 font-mono text-[11px] font-bold tracking-wide uppercase">
              você
            </span>
          )}
          <span className="font-mono text-xs text-muted-foreground">
            {relativeTime(comment.createdAt)}
            {comment.editedAt && ' · editado'}
          </span>
          {isMine && comment.status === 'ACTIVE' && (
            <div className="ml-auto">
              <OwnerMenu kind="comment" id={comment.id} onEdit={() => setEditing(true)} />
            </div>
          )}
          {canRemoveContent(
            { id: viewerId, roles: viewerRoles },
            { status: comment.status, authorId: comment.author?.id },
          ) && (
            <div className="ml-auto">
              <ModeratorMenu kind="comment" id={comment.id} />
            </div>
          )}
        </div>
        {placeholder ? (
          <p className="mt-0.5 mb-2.5 font-mono text-[13px] font-bold text-muted-foreground line-through">
            {placeholder}
          </p>
        ) : (
          <>
            {editing ? (
              <CommentEditor id={comment.id} body={comment.body ?? ''} onDone={() => setEditing(false)} />
            ) : (
              <div className="text-[15px] leading-snug font-medium">
                <Markdown>{comment.body ?? ''}</Markdown>
              </div>
            )}
            <div className="-ml-0.5 flex items-center gap-2 pb-1">
              <VoteBox kind="comment" id={comment.id} score={comment.score} myVote={comment.myVote} />
              {onReply && comment.status === 'ACTIVE' && canReply(comment.depth) && (
                <Button
                  className="h-11 text-[13px]"
                  onClick={() => onReply({ id: comment.id, nickname: nickname ?? 'usuário removido' })}
                >
                  Responder
                </Button>
              )}
              {comment.status === 'ACTIVE' && !isMine && (
                <ReportButton
                  target={{ kind: 'comment', id: comment.id, quote: comment.body ?? '' }}
                  ariaLabel={`Denunciar comentário de @${nickname ?? 'usuário removido'}`}
                />
              )}
            </div>
          </>
        )}
      </div>
    </div>
  )
}
