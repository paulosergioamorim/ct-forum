import { Link } from 'react-router'
import type { UserProfileResponse } from '@/api/generated/types/UserProfileResponse'
import { Avatar } from '@/components/ui/Avatar'
import { buttonVariants } from '@/components/ui/button'
import { Markdown } from '@/components/ui/Markdown'
import { cn } from '@/lib/cn'
import { invitesToFill, joinedLabel } from './profileRules'

type Props = { user: UserProfileResponse; courseName: string | null; isMine: boolean }

/** What anyone signed in sees of a user: the photo, the nickname and what they filled in. */
export function PublicProfile({ user, courseName, isMine }: Props) {
  return (
    <article className="flex flex-col border border-border bg-card shadow-2">
      <div className="flex items-center gap-3.5 border-b border-border bg-cat-1 p-3.5 text-cat-foreground">
        <Avatar
          nickname={user.nickname}
          avatarUrl={user.avatarUrl}
          className="size-16 border border-cat-foreground bg-cat-surface text-3xl font-semibold"
        />
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <h1 className="truncate text-[22px] leading-tight font-semibold tracking-tight">
            @{user.nickname}
          </h1>
          <p className="font-mono text-xs">
            {courseName && <span>{courseName} · </span>}
            {joinedLabel(user.createdAt)}
          </p>
        </div>
        {isMine && (
          <Link to="/profile" className={cn(buttonVariants({ variant: 'primary' }), 'no-underline')}>
            Editar
          </Link>
        )}
      </div>
      {user.about && (
        <div className="px-3.5 pt-3.5">
          <p className="text-[17px] leading-snug font-semibold">{user.about}</p>
        </div>
      )}
      {user.bio && (
        <div className="p-3.5">
          <Markdown>{user.bio}</Markdown>
        </div>
      )}
      {invitesToFill(user, isMine) && (
        <div className="p-3.5">
          <Link
            to="/profile"
            className="text-[15px] font-medium text-muted-foreground underline underline-offset-2"
          >
            Conte algo sobre você.
          </Link>
        </div>
      )}
    </article>
  )
}
