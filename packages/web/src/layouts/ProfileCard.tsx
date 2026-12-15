import { Link } from 'react-router'
import type { MeResponse } from '@/api/generated/types/MeResponse'
import { Avatar } from '@/components/ui/Avatar'
import { boxClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'

type Props = { me: Pick<MeResponse, 'nickname' | 'about' | 'avatarUrl'> }

/** The viewer in miniature, beside the content on a wide screen; it leads to `/profile`. */
export function ProfileCard({ me }: Props) {
  const about = me.about?.trim()
  return (
    <Link
      to="/profile"
      className={cn(boxClass, 'flex items-center gap-3 p-4 text-foreground no-underline hover:bg-muted')}
    >
      <Avatar nickname={me.nickname} avatarUrl={me.avatarUrl} className="size-12 text-lg" />
      <span className="flex min-w-0 flex-col gap-0.5">
        <span className="truncate text-sm font-semibold">@{me.nickname}</span>
        {about && <span className="line-clamp-3 text-[13px] text-muted-foreground">{about}</span>}
      </span>
    </Link>
  )
}
