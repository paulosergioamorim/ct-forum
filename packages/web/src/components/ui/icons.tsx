import type { ReactNode } from 'react'

function Icon({
  size = 24,
  fill,
  strokeWidth = 2.2,
  children,
}: {
  size?: number
  fill?: boolean
  strokeWidth?: number
  children: ReactNode
}) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill={fill ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="square"
      aria-hidden="true"
    >
      {children}
    </svg>
  )
}

export const MoonIcon = () => (
  <Icon size={20} fill strokeWidth={2}>
    <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z" />
  </Icon>
)
export const SunIcon = () => (
  <Icon size={20}>
    <circle cx="12" cy="12" r="4" />
    <path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1" />
  </Icon>
)
export const BellIcon = ({ size = 24 }: { size?: number }) => (
  <Icon size={size}>
    <path d="M5 18V9a7 7 0 0 1 14 0v9l2 2H3z" />
    <path d="M10 22h4" />
  </Icon>
)
export const HomeIcon = () => (
  <Icon fill>
    <path d="M12 3l10 9h-3v9h-5v-6h-4v6H5v-9H2z" />
  </Icon>
)
export const SearchIcon = () => (
  <Icon strokeWidth={2.4}>
    <circle cx="10.5" cy="10.5" r="6.5" />
    <path d="M16 16l5 5" />
  </Icon>
)
export const PlusIcon = () => (
  <Icon size={28} strokeWidth={2.6}>
    <path d="M12 4v16M4 12h16" />
  </Icon>
)
export const UserIcon = () => (
  <Icon>
    <circle cx="12" cy="8" r="4" />
    <path d="M4 21v-1a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v1" />
  </Icon>
)

export const ShieldIcon = () => (
  <Icon>
    <path d="M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z" />
  </Icon>
)

export const LockIcon = () => (
  <svg
    width="64"
    height="64"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2.2"
    strokeLinecap="square"
    aria-hidden="true"
  >
    <path d="M5 11h14v10H5z" />
    <path d="M8 11V7a4 4 0 0 1 8 0v4" />
  </svg>
)
export const MissingIcon = () => (
  <svg
    width="64"
    height="64"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2.2"
    strokeLinecap="square"
    aria-hidden="true"
  >
    <circle cx="11" cy="11" r="7" />
    <path d="M16 16l5 5M8.5 8.5l5 5M13.5 8.5l-5 5" />
  </svg>
)

export const CommentIcon = () => (
  <Icon size={20} strokeWidth={2.2}>
    <path d="M3 4h18v13H10l-5 4v-4H3z" />
  </Icon>
)
export const MentionIcon = () => (
  <Icon size={22} strokeWidth={2.2}>
    <circle cx="12" cy="12" r="4" />
    <path d="M16 8v5a3 3 0 0 0 6 0v-1a10 10 0 1 0-4 8" />
  </Icon>
)
export const BlockIcon = () => (
  <Icon size={22} strokeWidth={2.2}>
    <circle cx="12" cy="12" r="9" />
    <path d="M5.6 5.6l12.8 12.8" />
  </Icon>
)
export const PaperclipIcon = () => (
  <Icon size={16} strokeWidth={2.2}>
    <path d="M20 11l-8.5 8.5a5 5 0 0 1-7-7L13 4a3.3 3.3 0 0 1 4.7 4.7L9.2 17a1.7 1.7 0 0 1-2.4-2.4L14 7.5" />
  </Icon>
)
export const ArrowLeftIcon = () => (
  <Icon size={22} strokeWidth={2.4}>
    <path d="M20 12H4M11 5l-7 7 7 7" />
  </Icon>
)
export const VoteUpIcon = ({ size = 22 }: { size?: number }) => (
  <Icon size={size} fill strokeWidth={0}>
    <path d="M12 3l9 10h-5.5v8h-7v-8H3z" />
  </Icon>
)
export const VoteDownIcon = ({ size = 22 }: { size?: number }) => (
  <Icon size={size} fill strokeWidth={0}>
    <path d="M12 21l9-10h-5.5V3h-7v8H3z" />
  </Icon>
)
export const MoreIcon = () => (
  <Icon size={20} fill strokeWidth={0}>
    <path d="M3 10h4v4H3zM10 10h4v4h-4zM17 10h4v4h-4z" />
  </Icon>
)
export const FlagIcon = () => (
  <Icon size={18} fill>
    <path d="M4 22V3M4 4h15l-3 4 3 4H4z" />
  </Icon>
)
export const SendIcon = () => (
  <Icon size={22} fill strokeWidth={0}>
    <path d="M2 3l20 9-20 9 2-7.5 11-1.5-11-1.5z" />
  </Icon>
)
export const CloseIcon = () => (
  <Icon size={18} strokeWidth={2.4}>
    <path d="M5 5l14 14M19 5L5 19" />
  </Icon>
)
