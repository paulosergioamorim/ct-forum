export type Theme = 'light' | 'dark'

export const THEME_KEY = 'forum.theme'

/** The saved choice wins; with none, the system's preference decides. */
export function resolveTheme(choice: string | null, systemDark: boolean): Theme {
  if (choice === 'light' || choice === 'dark') return choice
  return systemDark ? 'dark' : 'light'
}

type Media = {
  matches: boolean
  addEventListener: (type: 'change', listener: () => void) => void
  removeEventListener: (type: 'change', listener: () => void) => void
}

/**
 * The theme as an external store for `useSyncExternalStore`: it reads `localStorage` and the
 * system preference, and keeps the `dark` class of the root element in step.
 */
export function createThemeStore(
  storage: Pick<Storage, 'getItem' | 'setItem'>,
  media: Media,
  root: HTMLElement,
) {
  const listeners = new Set<() => void>()
  const current = () => resolveTheme(storage.getItem(THEME_KEY), media.matches)
  const apply = () => root.classList.toggle('dark', current() === 'dark')
  const notify = () => {
    apply()
    for (const listener of listeners) listener()
  }

  return {
    getSnapshot: current,
    apply,
    toggle() {
      storage.setItem(THEME_KEY, current() === 'dark' ? 'light' : 'dark')
      notify()
    },
    subscribe(listener: () => void) {
      if (listeners.size === 0) media.addEventListener('change', notify)
      listeners.add(listener)
      return () => {
        listeners.delete(listener)
        if (listeners.size === 0) media.removeEventListener('change', notify)
      }
    },
  }
}
