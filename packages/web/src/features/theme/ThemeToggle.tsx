import { useSyncExternalStore } from 'react'
import { Button } from '@/components/ui/button'
import { MoonIcon, SunIcon } from '@/components/ui/icons'
import { themeStore } from './themeStore'

export function ThemeToggle({ className }: { className?: string }) {
  const theme = useSyncExternalStore(themeStore.subscribe, themeStore.getSnapshot)
  return (
    <Button
      size="icon"
      className={className}
      aria-label="Alternar tema claro e escuro"
      onClick={themeStore.toggle}
    >
      {theme === 'dark' ? <SunIcon /> : <MoonIcon />}
    </Button>
  )
}
