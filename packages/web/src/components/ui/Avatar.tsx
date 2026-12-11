import { cn } from '@/lib/cn'

type Props = {
  nickname?: string | undefined
  /** The photo of the user; the initial of the nickname shows in its place. */
  avatarUrl?: string | undefined
  /** Size, border and colours of the box. */
  className?: string
}

/** The photo of a user, or the first letter of the nickname when there is none. */
export function Avatar({ nickname, avatarUrl, className }: Props) {
  return (
    <div
      aria-hidden="true"
      className={cn('flex flex-none items-center justify-center overflow-hidden', className)}
    >
      {avatarUrl ? (
        <img src={avatarUrl} alt="" className="size-full object-cover" />
      ) : (
        (nickname ?? '?').charAt(0).toUpperCase()
      )}
    </div>
  )
}
