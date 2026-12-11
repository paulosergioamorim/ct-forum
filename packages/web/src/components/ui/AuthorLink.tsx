import type { ComponentProps } from 'react'
import { Link } from 'react-router'
import { cn } from '@/lib/cn'

type Props = Omit<ComponentProps<typeof Link>, 'to'> & {
  /** Who wrote it; nobody (a deleted account, hidden content) leaves the text without a link. */
  author: { id: string } | null | undefined
}

/** The way to the public profile of an author. */
export function AuthorLink({ author, className, children, ...rest }: Props) {
  if (!author) return <span className={className}>{children}</span>
  return (
    <Link
      to={`/users/${author.id}`}
      className={cn('text-inherit no-underline hover:underline', className)}
      {...rest}
    >
      {children}
    </Link>
  )
}
