import { Link } from 'react-router'
import type { UserProfileResponse } from '@/api/generated/types/UserProfileResponse'
import { Avatar } from '@/components/ui/Avatar'
import { buttonVariants } from '@/components/ui/button'
import { Markdown } from '@/components/ui/Markdown'
import { boxClass } from '@/components/ui/styles'
import { invitesToFill, joinedLabel } from './profileRules'

type Props = { user: UserProfileResponse; courseName: string | null; isMine: boolean; hideEdit?: boolean }

/** What anyone signed in sees of a user: the photo, the nickname and what they filled in. */
export function PublicProfile({ user, courseName, isMine, hideEdit = false }: Props) {
  return (
    <article className={boxClass}>
      <div className="flex flex-wrap items-center gap-4 p-4">
        <Avatar
          nickname={user.nickname}
          avatarUrl={user.avatarUrl}
          className="size-16 text-2xl md:size-20 md:text-3xl"
        />
        <div className="flex min-w-36 flex-1 flex-col gap-1">
          <h1 className="truncate text-xl font-semibold">@{user.nickname}</h1>
          <p className="text-sm text-muted-foreground">
            {courseName && <span>{courseName} · </span>}
            {joinedLabel(user.createdAt)}
          </p>
        </div>
        {isMine && !hideEdit && (
          <Link to="/profile" className={buttonVariants()}>
            Editar
          </Link>
        )}
      </div>
      {user.about && (
        <div className="px-4 pb-4">
          <p className="text-[15px] wrap-anywhere">{user.about}</p>
        </div>
      )}
      {user.bio && (
        <div className="max-w-[80ch] border-t border-border px-4 py-2 text-[15px]">
          <Markdown>{user.bio}</Markdown>
        </div>
      )}
      {invitesToFill(user, isMine) && (
        <div className="border-t border-border p-4">
          <Link to="/profile" className="text-sm text-accent underline-offset-2 hover:underline">
            Conte algo sobre você.
          </Link>
        </div>
      )}
    </article>
  )
}
