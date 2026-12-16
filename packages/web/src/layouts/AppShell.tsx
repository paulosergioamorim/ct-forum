import { MotionConfig, motion } from 'motion/react'
import type { ReactNode } from 'react'
import { NavLink, Outlet, useLocation, useMatches, useNavigation } from 'react-router'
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
import { FADE, SLIDE } from '@/lib/motion'
import { Brand } from './Brand'
import { ProfileCard } from './ProfileCard'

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
        'flex h-15 items-center gap-2 border-b border-border bg-muted px-4 md:col-span-2',
        hiddenOnPhone && 'max-md:hidden',
      )}
    >
      <div className="flex-1">
        <Brand />
      </div>
      {me && (
        <span className="sr-only text-sm font-medium sm:not-sr-only sm:mr-2 xl:sr-only">@{me.nickname}</span>
      )}
      <ThemeToggle />
      <NavLink
        to="/notifications"
        aria-label={count > 0 ? `Notificações, ${count} não lidas` : 'Notificações'}
        className={cn(buttonVariants({ size: 'icon' }), 'relative')}
      >
        <BellIcon size={18} />
        {count > 0 && (
          <span className="absolute -top-1.5 -right-1.5 flex h-4.5 min-w-4.5 items-center justify-center rounded-full bg-primary px-1 text-[11px] font-semibold text-primary-foreground tabular-nums ring-2 ring-muted">
            {count}
          </span>
        )}
      </NavLink>
    </header>
  )
}

/** The icon of a destination; the profile's is the photo of the user (their initial without one) once it is known. */
function iconOf(destination: Destination, me: MeResponse | undefined): ReactNode {
  if (destination.to !== '/profile' || !me) return destination.icon
  return <Avatar nickname={me.nickname} avatarUrl={me.avatarUrl} className="size-5 text-[11px]" />
}

/** The bottom tab bar of a phone; a rail of icons from 768 px; the first column, with the names, from 1280 px. */
function Navigation({ hiddenOnPhone }: { hiddenOnPhone: boolean }) {
  const { data: me } = useGetMe()
  const roles = me?.roles ?? []
  const visible = destinations.filter(({ required }) => !required || canAccess(required, roles))
  return (
    <nav
      aria-label="Navegação principal"
      className={cn(
        'flex h-16 items-center justify-around border-t border-border bg-card px-2 md:row-start-2 md:h-auto md:flex-col md:items-stretch md:justify-start md:gap-1 md:overflow-y-auto md:border-t-0 md:border-r md:p-3 xl:p-4',
        hiddenOnPhone && 'max-md:hidden',
      )}
    >
      {visible.map((destination) => (
        <NavLink
          key={destination.to}
          to={destination.to}
          end={destination.end}
          aria-label={destination.label}
          title={destination.label}
          className={({ isActive }) =>
            cn(
              'relative isolate flex size-12 flex-none items-center justify-center gap-3 rounded-md text-sm no-underline md:size-10 xl:h-9 xl:w-auto xl:justify-start xl:px-3',
              destination.create
                ? 'bg-primary font-medium text-primary-foreground hover:bg-primary-hover'
                : 'text-foreground hover:bg-hover',
              isActive && 'font-semibold',
            )
          }
        >
          {({ isActive }) => (
            <>
              {isActive && !destination.create && (
                <motion.span
                  layoutId="current-destination"
                  transition={SLIDE}
                  className="absolute inset-0 -z-10 rounded-md bg-hover"
                />
              )}
              {iconOf(destination, me)}
              <span aria-hidden="true" className="hidden xl:inline">
                {destination.label}
              </span>
            </>
          )}
        </NavLink>
      ))}
    </nav>
  )
}

/** The third column, kept free for what comes next; for now it holds the viewer's card. */
function SideColumn() {
  const { data: me } = useGetMe()
  return (
    <aside aria-label="Painel lateral" className="sticky top-6 my-6 hidden self-start xl:block">
      {me && <ProfileCard me={me} />}
    </aside>
  )
}

/** A thin bar on top while the router reads a route's data: the old page stays until then, and a click must show it was heard. Like `Loading`, it waits 200 ms, so a quick answer shows nothing. */
function NavigationProgress() {
  if (useNavigation().state !== 'loading') return null
  return (
    <div
      role="progressbar"
      aria-label="Abrindo a página"
      className="loading-delay fixed inset-x-0 top-0 z-50 h-0.5 overflow-hidden"
    >
      <motion.div
        className="h-full w-1/3 bg-primary"
        initial={{ x: '-100%' }}
        animate={{ x: '300%' }}
        transition={{ duration: 1, ease: 'easeInOut', repeat: Infinity }}
      />
    </div>
  )
}

/** The scroll root outlives the pages it shows, so a page that comes in takes it back to the top. */
function startAtTop(page: HTMLElement | null) {
  const root = page?.closest('[data-scroll-root]')
  if (root) root.scrollTop = 0
}

/**
 * A route with `handle: { ownChrome: true }` draws its own top bar and bottom bar on a phone (the Post
 * screen: back, title, theme, menu on top, the comment composer below), so the shell hides its header and
 * tab bar there. A route with `handle: { ownHeader: true }` (Search) draws only its own top bar and keeps
 * the tab bar. From `md` the shell is the same on every route.
 */
export function AppShell() {
  const { pathname } = useLocation()
  const handles = useMatches().map(
    (match) => match.handle as { ownChrome?: boolean; ownHeader?: boolean } | undefined,
  )
  const waiting = useNavigation().state === 'loading'
  const ownChrome = handles.some((handle) => handle?.ownChrome)
  const ownHeader = ownChrome || handles.some((handle) => handle?.ownHeader)
  return (
    <MotionConfig reducedMotion="user">
      <div
        className={cn(
          'grid h-dvh grid-cols-[minmax(0,1fr)] overflow-hidden md:grid-cols-[4rem_minmax(0,1fr)] md:grid-rows-[auto_1fr] xl:grid-cols-[16rem_minmax(0,1fr)]',
          ownChrome && 'grid-rows-[1fr]',
          !ownChrome && ownHeader && 'grid-rows-[1fr_auto]',
          !ownHeader && 'grid-rows-[auto_1fr_auto]',
        )}
      >
        <NavigationProgress />
        <Header hiddenOnPhone={ownHeader} />
        <div data-scroll-root className="relative min-h-0 overflow-y-auto md:col-start-2 md:row-start-2">
          <div className="mx-auto grid min-h-full w-full grid-cols-[minmax(0,1fr)] xl:max-w-[80rem] xl:grid-cols-[minmax(0,1fr)_18.5rem] xl:gap-8 xl:px-8">
            <main aria-busy={waiting} className="flex flex-col">
              <motion.div
                key={pathname}
                ref={startAtTop}
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                transition={FADE}
                className="flex w-full flex-1 flex-col p-4 md:mx-auto md:max-w-[56rem] md:p-6 xl:px-0"
              >
                <Outlet />
              </motion.div>
            </main>
            <SideColumn />
          </div>
        </div>
        <Navigation hiddenOnPhone={ownChrome} />
        <Toaster />
      </div>
    </MotionConfig>
  )
}
