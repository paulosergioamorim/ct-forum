import { cn } from '@/lib/cn'

type Props = {
  nickname?: string | undefined
  avatarUrl?: string | undefined
  className?: string
}

/** The photo of a user, or the first letter of the nickname when there is none. */
export function Avatar({ nickname, avatarUrl, className }: Props) {
  return (
    <div
      aria-hidden="true"
      className={cn(
        'flex flex-none items-center justify-center overflow-hidden rounded-full bg-accent-muted font-semibold text-accent',
        className,
      )}
    >
      {avatarUrl ? (
        <img src={avatarUrl} alt="" className="size-full object-cover" />
      ) : (
        (nickname ?? '?').charAt(0).toUpperCase()
      )}
    </div>
  )
}
