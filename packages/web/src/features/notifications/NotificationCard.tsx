import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { NotificationResponse } from '@/api/generated/types/NotificationResponse'
import { BlockIcon, CommentIcon, MentionIcon } from '@/components/ui/icons'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'
import { type CardKind, cardKind, excerptText, headlineText, REMOVED_TEXT } from './notificationRules'

const ICON_BAND: Record<CardKind, string> = {
  reply: 'bg-cat-1',
  mention: 'bg-highlight',
  removed: 'bg-forbidden',
}

const ICONS: Record<CardKind, () => ReactNode> = {
  reply: CommentIcon,
  mention: MentionIcon,
  removed: BlockIcon,
}

type Props = {
  notification: NotificationResponse
  /** Runs when the card is opened, before the post screen shows. */
  onOpen: () => void
}

/** A notification, as the prototype's `Notificacoes` draws it; opening it leads to its post. */
export function NotificationCard({ notification, onOpen }: Props) {
  const kind = cardKind(notification)
  const Icon = ICONS[kind]
  const excerpt = excerptText(notification)
  return (
    <Link
      to={`/posts/${notification.postId}`}
      onClick={onOpen}
      className={cn(
        'flex border-2 border-foreground text-left text-foreground no-underline',
        notification.read ? 'bg-notification-read' : 'bg-notification-unread shadow-2',
      )}
    >
      <div
        aria-hidden="true"
        className={cn(
          'flex w-[52px] flex-none items-start justify-center border-r border-border pt-3.5 text-cat-foreground',
          ICON_BAND[kind],
        )}
      >
        <Icon />
      </div>
      <div className="flex min-w-0 flex-1 flex-col gap-1.5 px-3 pt-3 pb-2.5">
        <div className="flex items-center gap-2">
          <span className="flex-1 text-[15px] leading-[1.3] font-semibold">{headlineText(notification)}</span>
          {!notification.read && (
            <span className="flex-none border border-foreground bg-primary px-1.5 py-0.5 font-mono text-[11px] font-bold tracking-wide text-primary-foreground uppercase">
              nova
            </span>
          )}
        </div>
        {excerpt && (
          <span className="text-sm leading-[1.4] font-medium text-muted-foreground">{excerpt}</span>
        )}
        {kind === 'removed' && (
          <span className="font-mono text-xs font-bold text-muted-foreground line-through">
            {REMOVED_TEXT}
          </span>
        )}
        <span className="font-mono text-xs text-muted-foreground">
          {relativeTime(notification.createdAt)}
        </span>
      </div>
    </Link>
  )
}
