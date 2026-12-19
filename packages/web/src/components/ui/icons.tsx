import type { ReactNode } from 'react'

type Size = { size?: number }

/** One family of icons: an outline with round ends. A `fill` icon is a solid shape. */
function Icon({ size = 20, fill, children }: Size & { fill?: boolean; children: ReactNode }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill={fill ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      className="flex-none"
    >
      {children}
    </svg>
  )
}

export const MoonIcon = () => (
  <Icon size={18}>
    <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z" />
  </Icon>
)
export const SunIcon = () => (
  <Icon size={18}>
    <circle cx="12" cy="12" r="4" />
    <path d="M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
  </Icon>
)
export const BellIcon = ({ size }: Size) => (
  <Icon size={size}>
    <path d="M6 9a6 6 0 0 1 12 0c0 6 2.5 7.5 2.5 7.5h-17S6 15 6 9z" />
    <path d="M10 20a2.2 2.2 0 0 0 4 0" />
  </Icon>
)
export const HomeIcon = () => (
  <Icon>
    <path d="M3.5 10.5L12 3.5l8.5 7V19a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 19z" />
    <path d="M9.5 20.5v-6h5v6" />
  </Icon>
)
export const SearchIcon = ({ size }: Size) => (
  <Icon size={size}>
    <circle cx="11" cy="11" r="7" />
    <path d="M16.2 16.2L21 21" />
  </Icon>
)
export const PlusIcon = ({ size }: Size) => (
  <Icon size={size}>
    <path d="M12 5v14M5 12h14" />
  </Icon>
)
export const UserIcon = () => (
  <Icon>
    <circle cx="12" cy="8" r="4" />
    <path d="M4.5 20.5a7.5 7.5 0 0 1 15 0" />
  </Icon>
)
export const GearIcon = () => (
  <Icon>
    <circle cx="12" cy="12" r="3" />
    <path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z" />
  </Icon>
)
export const ShieldIcon = () => (
  <Icon>
    <path d="M12 3l7.5 2.8V12c0 4.7-3.2 7.8-7.5 9-4.3-1.2-7.5-4.3-7.5-9V5.8z" />
  </Icon>
)
export const LockIcon = () => (
  <Icon size={40}>
    <rect x="5" y="11" width="14" height="9.5" rx="1.5" />
    <path d="M8 11V7.5a4 4 0 0 1 8 0V11" />
  </Icon>
)
export const MissingIcon = () => (
  <Icon size={40}>
    <circle cx="11" cy="11" r="7" />
    <path d="M16.2 16.2L21 21M8.8 8.8l4.4 4.4M13.2 8.8l-4.4 4.4" />
  </Icon>
)
export const CommentIcon = ({ size = 16 }: Size) => (
  <Icon size={size}>
    <path d="M5 4h14a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 19 16h-7.5L7 20v-4H5a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 5 4z" />
  </Icon>
)
export const MentionIcon = () => (
  <Icon size={16}>
    <circle cx="12" cy="12" r="4" />
    <path d="M16 8v5a2.8 2.8 0 0 0 5.5 0v-1a9.5 9.5 0 1 0-3.8 7.6" />
  </Icon>
)
export const BlockIcon = () => (
  <Icon size={16}>
    <circle cx="12" cy="12" r="9" />
    <path d="M5.8 5.8l12.4 12.4" />
  </Icon>
)
export const PaperclipIcon = () => (
  <Icon size={16}>
    <path d="M20 11l-8.5 8.5a5 5 0 0 1-7-7L13 4a3.3 3.3 0 0 1 4.7 4.7L9.2 17a1.7 1.7 0 0 1-2.4-2.4L14 7.5" />
  </Icon>
)
export const ArrowLeftIcon = () => (
  <Icon>
    <path d="M20 12H4M10.5 5.5L4 12l6.5 6.5" />
  </Icon>
)
export const ChevronRightIcon = () => (
  <Icon size={16}>
    <path d="M9 5l7 7-7 7" />
  </Icon>
)
export const ExternalIcon = () => (
  <Icon size={16}>
    <path d="M13.5 4H20v6.5M20 4l-9 9M18 14v4.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 4 18.5v-11A1.5 1.5 0 0 1 5.5 6H10" />
  </Icon>
)
export const VoteUpIcon = ({ size = 18 }: Size) => (
  <Icon size={size}>
    <path d="M12 20V5M5.5 11.5L12 5l6.5 6.5" />
  </Icon>
)
export const VoteDownIcon = ({ size = 18 }: Size) => (
  <Icon size={size}>
    <path d="M12 4v15M5.5 12.5L12 19l6.5-6.5" />
  </Icon>
)
export const MoreIcon = () => (
  <Icon size={18} fill>
    <path d="M5 12h.01M12 12h.01M19 12h.01" strokeWidth={3} />
  </Icon>
)
export const FlagIcon = () => (
  <Icon size={16}>
    <path d="M5 21V4M5 4.5h13.5l-3 4.2 3 4.3H5" />
  </Icon>
)
export const SendIcon = () => (
  <Icon size={18}>
    <path d="M4 4l17 8-17 8 2.5-8zM6.5 12H21" />
  </Icon>
)
export const HelpIcon = () => (
  <Icon size={18}>
    <circle cx="12" cy="12" r="9" />
    <path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 17h.01" />
  </Icon>
)
export const CloseIcon = () => (
  <Icon size={18}>
    <path d="M6 6l12 12M18 6L6 18" />
  </Icon>
)
export const CheckIcon = ({ size = 18 }: Size) => (
  <Icon size={size}>
    <path d="M4.5 12.5l5 5 10-11" />
  </Icon>
)
export const AlertIcon = () => (
  <Icon size={18}>
    <circle cx="12" cy="12" r="9" />
    <path d="M12 7.5v5.5M12 16.5h.01" />
  </Icon>
)
