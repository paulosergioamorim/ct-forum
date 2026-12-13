import type { ReactNode } from 'react'
import { NavLink, Outlet, useMatches } from 'react-router'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useGetUnreadNotificationCount } from '@/api/generated/hooks/useGetUnreadNotificationCount'
import type { MeResponse } from '@/api/generated/types/MeResponse'
import { Avatar } from '@/components/ui/Avatar'
import { buttonVariants } from '@/components/ui/button'
import { BellIcon, HomeIcon, PlusIcon, SearchIcon, ShieldIcon, UserIcon } from '@/components/ui/icons'
import { Toaster } from '@/components/ui/Toaster'
import { canAccess, ROUTE_ROLES } from '@/features/auth'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'

type Destination = {
  to: string
  label: string
  icon: ReactNode
  end?: boolean
  create?: boolean
  /** Shown only to these roles; without it, to everyone. */
  required?: readonly string[]
}

const destinations: Destination[] = [
  { to: '/', label: 'Início', icon: <HomeIcon />, end: true },
  { to: '/search', label: 'Buscar', icon: <SearchIcon /> },
  { to: '/new', label: 'Criar post', icon: <PlusIcon />, create: true },
  { to: '/notifications', label: 'Notificações', icon: <BellIcon /> },
  { to: '/profile', label: 'Perfil', icon: <UserIcon /> },
  { to: '/admin', label: 'Admin', icon: <ShieldIcon />, required: ROUTE_ROLES['/admin'] },
]

function Header({ hiddenOnPhone }: { hiddenOnPhone: boolean }) {
  const { data: me } = useGetMe()
  const { data: unread } = useGetUnreadNotificationCount()
  const count = unread?.count ?? 0

  return (
    <header
      className={cn(
        'flex items-center gap-2.5 border-b border-border bg-card px-4 pt-3.5 pb-3 lg:col-span-2',
        hiddenOnPhone && 'max-lg:hidden',
      )}
    >
      <div className="flex size-11 items-center justify-center border border-border bg-primary text-lg font-semibold tracking-tight text-primary-foreground shadow-1">
        CT
      </div>
      <div className="flex-1 text-[26px] font-semibold tracking-tight">Fórum</div>
      {me && <span className="sr-only font-mono text-sm font-bold sm:not-sr-only">@{me.nickname}</span>}
      <ThemeToggle />
      <NavLink
        to="/notifications"
        aria-label={count > 0 ? `Notificações, ${count} não lidas` : 'Notificações'}
        className={cn(buttonVariants({ size: 'icon' }), 'relative')}
      >
        <BellIcon size={20} />
        {count > 0 && (
          <span className="absolute -top-2.5 -right-2.5 flex h-6 min-w-6 items-center justify-center border border-foreground bg-highlight px-1 font-mono text-[13px] font-bold text-highlight-foreground">
            {count}
          </span>
        )}
      </NavLink>
    </header>
  )
}

/** The icon of a destination; the profile's is the photo of the user (their initial without one) once it is known. */
function iconOf(destination: (typeof destinations)[number], me: MeResponse | undefined): ReactNode {
  if (destination.to !== '/profile' || !me) return destination.icon
  return (
    <Avatar
      nickname={me.nickname}
      avatarUrl={me.avatarUrl}
      className="size-7 border border-foreground bg-cat-1 text-sm font-semibold text-cat-foreground"
    />
  )
}

function Navigation({ hiddenOnPhone }: { hiddenOnPhone: boolean }) {
  const { data: me } = useGetMe()
  const roles = me?.roles ?? []
  const visible = destinations.filter(({ required }) => !required || canAccess(required, roles))
  return (
    <nav
      aria-label="Navegação principal"
      className={cn(
        'flex h-19 items-center justify-around border-t border-border bg-card px-3 lg:row-start-2 lg:h-auto lg:flex-col lg:items-stretch lg:justify-start lg:gap-2 lg:border-t-0 lg:border-r lg:p-4',
        hiddenOnPhone && 'max-lg:hidden',
      )}
    >
      {visible.map((destination) => {
        const { to, label, end, create } = destination
        return (
          <NavLink
            key={to}
            to={to}
            end={end}
            aria-label={label}
            className={({ isActive }) =>
              cn(
                'flex items-center justify-center gap-3 border-2 lg:justify-start lg:px-3',
                create
                  ? 'size-15 border-foreground bg-primary text-primary-foreground shadow-1 lg:size-auto lg:min-h-12'
                  : 'size-13 lg:size-auto lg:min-h-12',
                !create &&
                  (isActive
                    ? 'border-foreground bg-highlight text-highlight-foreground'
                    : 'border-transparent'),
                create && isActive && 'bg-highlight text-highlight-foreground',
              )
            }
          >
            {iconOf(destination, me)}
            <span aria-hidden="true" className="hidden font-semibold lg:inline">
              {label}
            </span>
          </NavLink>
        )
      })}
    </nav>
  )
}

/**
 * A route with `handle: { ownChrome: true }` draws its own top bar and bottom bar on a phone (the Post
 * screen: back, title, theme, menu on top, the comment composer below), so the shell hides its header and
 * tab bar there. A route with `handle: { ownHeader: true }` (Search) draws only its own top bar and keeps
 * the tab bar. From `lg` the shell is the same on every route.
 */
export function AppShell() {
  const handles = useMatches().map(
    (match) => match.handle as { ownChrome?: boolean; ownHeader?: boolean } | undefined,
  )
  const ownChrome = handles.some((handle) => handle?.ownChrome)
  const ownHeader = ownChrome || handles.some((handle) => handle?.ownHeader)
  return (
    <div
      className={cn(
        'grid h-dvh overflow-hidden lg:grid-cols-[15rem_1fr] lg:grid-rows-[auto_1fr]',
        ownChrome && 'grid-rows-[1fr] lg:grid-rows-[auto_1fr]',
        !ownChrome && ownHeader && 'grid-rows-[1fr_auto] lg:grid-rows-[auto_1fr]',
        !ownHeader && 'grid-rows-[auto_1fr_auto]',
      )}
    >
      <Header hiddenOnPhone={ownHeader} />
      <main data-scroll-root className="relative min-h-0 overflow-y-auto lg:col-start-2 lg:row-start-2">
        <div className="flex min-h-full w-full flex-col p-4 lg:max-w-[72ch] lg:p-6">
          <Outlet />
        </div>
      </main>
      <Navigation hiddenOnPhone={ownChrome} />
      <Toaster />
    </div>
  )
}
