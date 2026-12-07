import { useSyncExternalStore } from 'react'
import { themeStore } from '../lib/themeStore'
import { MoonIcon, SunIcon } from './icons'
import { Button } from './ui/button'

export function ThemeToggle() {
  const theme = useSyncExternalStore(themeStore.subscribe, themeStore.getSnapshot)
  return (
    <Button size="icon" aria-label="Alternar tema claro e escuro" onClick={themeStore.toggle}>
      {theme === 'dark' ? <SunIcon /> : <MoonIcon />}
    </Button>
  )
}
