import { createThemeStore } from './theme'

export const themeStore = createThemeStore(
  window.localStorage,
  window.matchMedia('(prefers-color-scheme: dark)'),
  document.documentElement,
)
