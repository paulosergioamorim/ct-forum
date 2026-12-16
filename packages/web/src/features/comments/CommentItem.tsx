import { useState } from 'react'
import type { CommentResponse } from '@/api/generated/types/CommentResponse'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { Button } from '@/components/ui/button'
import { Markdown } from '@/components/ui/Markdown'
import { badgeClass, boxClass } from '@/components/ui/styles'
import { CommentEditor, OwnerMenu } from '@/features/edits'
import { canRemoveContent, ModeratorMenu } from '@/features/moderation'
import { ReportButton } from '@/features/reports'
import { VoteBox } from '@/features/votes'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'
import { badgesOf, canReply, indentLevel, placeholderOf } from './commentTree'

const INDENT = ['pl-0', 'pl-4', 'pl-8'] as const

type Props = {
  comment: CommentResponse
  postAuthorId?: string
  viewerId?: string
  viewerRoles?: readonly string[]
  /** Present while the post takes comments: "Responder" sets the reply target. */
  onReply?: (target: { id: string; nickname: string }) => void
}

/** One comment of the tree. */
export function CommentItem({ comment, postAuthorId, viewerId, viewerRoles, onReply }: Props) {
  const [editing, setEditing] = useState(false)
  const level = indentLevel(comment.depth)
  const { isPostAuthor, isMine } = badgesOf(comment.author, postAuthorId, viewerId)
  const nickname = comment.author?.nickname
  const placeholder = placeholderOf(comment.status)
  return (
    <div className={cn('flex', INDENT[level])} data-depth={comment.depth}>
      <div className={cn(boxClass, 'min-w-0 flex-1')}>
        <div className="flex min-h-11 items-center gap-2 rounded-t-[5px] border-b border-border bg-muted px-3 py-1 text-[13px]">
          <AuthorLink author={comment.author} tabIndex={-1} aria-hidden="true">
            <Avatar nickname={nickname} avatarUrl={comment.author?.avatarUrl} className="size-6 text-xs" />
          </AuthorLink>
          <div className="flex min-w-0 flex-1 flex-wrap items-center gap-x-2 gap-y-1">
            <AuthorLink author={comment.author} className="truncate font-semibold">
              @{nickname ?? 'usuário removido'}
            </AuthorLink>
            <span className="text-muted-foreground">
              {relativeTime(comment.createdAt)}
              {comment.editedAt && ' · editado'}
            </span>
            {isPostAuthor && <span className={cn(badgeClass, 'border-accent text-accent')}>autor</span>}
            {isMine && <span className={cn(badgeClass, 'border-border text-muted-foreground')}>você</span>}
          </div>
          {isMine && comment.status === 'ACTIVE' && (
            <OwnerMenu kind="comment" id={comment.id} onEdit={() => setEditing(true)} />
          )}
          {canRemoveContent(
            { id: viewerId, roles: viewerRoles },
            { status: comment.status, authorId: comment.author?.id },
          ) && <ModeratorMenu kind="comment" id={comment.id} />}
        </div>
        {placeholder ? (
          <p className="px-4 py-3 text-sm text-muted-foreground italic">{placeholder}</p>
        ) : (
          <div className="flex flex-col gap-2 px-4 pt-2 pb-3">
            {editing ? (
              <CommentEditor id={comment.id} body={comment.body ?? ''} onDone={() => setEditing(false)} />
            ) : (
              <div className="text-sm">
                <Markdown>{comment.body ?? ''}</Markdown>
              </div>
            )}
            <div className="flex items-center gap-1.5">
              <VoteBox kind="comment" id={comment.id} score={comment.score} myVote={comment.myVote} />
              {onReply && comment.status === 'ACTIVE' && canReply(comment.depth) && (
                <Button
                  variant="ghost"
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
          </div>
        )}
      </div>
    </div>
  )
}
