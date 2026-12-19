import { AnimatePresence, motion } from 'motion/react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { NotificationResponse } from '@/api/generated/types/NotificationResponse'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { BlockIcon, CommentIcon, MentionIcon } from '@/components/ui/icons'
import { cn } from '@/lib/cn'
import { LEAVE } from '@/lib/motion'
import { relativeTime } from '@/lib/relativeTime'
import { type CardKind, cardKind, excerptText, headlineText, REMOVED_TEXT } from './notificationRules'

const ICON_TONE: Record<CardKind, string> = {
  reply: 'text-success',
  mention: 'text-accent',
  removed: 'text-muted-foreground',
  moderation: 'text-destructive',
}

const ICONS: Record<CardKind, (props: { size?: number }) => ReactNode> = {
  reply: CommentIcon,
  mention: MentionIcon,
  removed: BlockIcon,
  moderation: BlockIcon,
}

type Props = {
  notification: NotificationResponse
  /** Runs when the card is opened, before the post screen shows. */
  onOpen: () => void
}

/** A notification; opening it leads to its post. */
export function NotificationCard({ notification, onOpen }: Props) {
  const kind = cardKind(notification)
  const Icon = ICONS[kind]
  const excerpt = excerptText(notification)
  return (
    <article
      className={cn(
        'relative flex gap-3 px-4 py-3.5 text-sm transition-colors duration-300',
        notification.read ? 'hover:bg-muted' : 'bg-accent-muted/45 hover:bg-accent-muted/80',
      )}
    >
      <span aria-hidden="true" className={cn('flex-none pt-0.5', ICON_TONE[kind])}>
        <Icon />
      </span>
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <div className="flex items-start gap-2">
          <Headline notification={notification} onOpen={onOpen} />
          <AnimatePresence initial={false}>
            {!notification.read && (
              <motion.span
                exit={{ opacity: 0, transition: LEAVE }}
                className="flex flex-none items-center gap-1.5 text-xs leading-5 font-medium text-accent"
              >
                <span aria-hidden="true" className="size-2 rounded-full bg-accent" />
                <span>nova</span>
              </motion.span>
            )}
          </AnimatePresence>
        </div>
        {excerpt && <span className="wrap-anywhere text-muted-foreground">{excerpt}</span>}
        {kind === 'removed' && <span className="text-muted-foreground italic">{REMOVED_TEXT}</span>}
        <span className="relative z-10 flex items-center gap-1.5 self-start text-[13px] text-muted-foreground">
          {notification.actor && (
            <AuthorLink author={notification.actor} className="flex items-center gap-1.5 font-medium">
              <Avatar
                nickname={notification.actor.nickname}
                avatarUrl={notification.actor.avatarUrl}
                className="size-5 text-[11px]"
              />
              @{notification.actor.nickname}
            </AuthorLink>
          )}
          {relativeTime(notification.createdAt)}
        </span>
      </div>
    </article>
  )
}

/** The sentence of the card: a link to the post, or, for a notice with no post (a ban), a button that only marks it read. */
function Headline({ notification, onOpen }: Props) {
  const className = cn(
    'flex-1 wrap-anywhere text-left text-foreground no-underline after:absolute after:inset-0',
    !notification.read && 'font-semibold',
  )
  if (!notification.postId) {
    return (
      <button type="button" onClick={onOpen} className={className}>
        {headlineText(notification)}
      </button>
    )
  }
  return (
    <Link to={`/posts/${notification.postId}`} onClick={onOpen} className={className}>
      {headlineText(notification)}
    </Link>
  )
}
