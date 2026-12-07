import { beforeEach, expect, test, vi } from 'vitest'
import { createThemeStore, resolveTheme, THEME_KEY } from './theme'

function memoryStorage() {
  const data = new Map<string, string>()
  return {
    getItem: (k: string) => data.get(k) ?? null,
    setItem: (k: string, v: string) => void data.set(k, v),
  }
}

function fakeMedia(matches: boolean) {
  const listeners = new Set<() => void>()
  return {
    matches,
    addEventListener: (_: string, l: () => void) => void listeners.add(l),
    removeEventListener: (_: string, l: () => void) => void listeners.delete(l),
    change(next: boolean) {
      this.matches = next
      for (const l of listeners) l()
    },
  }
}

let root: HTMLElement
beforeEach(() => {
  root = document.createElement('html')
})

test('system dark with no choice is dark; a saved light choice beats a dark system', () => {
  expect(resolveTheme(null, true)).toBe('dark')
  expect(resolveTheme(null, false)).toBe('light')
  expect(resolveTheme('light', true)).toBe('light')
  expect(resolveTheme('dark', false)).toBe('dark')
  expect(resolveTheme('garbage', false)).toBe('light')
})

test('first visit follows the system and puts the dark class on the root', () => {
  const store = createThemeStore(memoryStorage(), fakeMedia(true), root)
  store.apply()
  expect(store.getSnapshot()).toBe('dark')
  expect(root.classList.contains('dark')).toBe(true)
})

test('toggling switches at once, notifies and keeps the choice for the next visit', () => {
  const storage = memoryStorage()
  const media = fakeMedia(true)
  const store = createThemeStore(storage, media, root)
  const listener = vi.fn()
  store.subscribe(listener)

  store.toggle()

  expect(root.classList.contains('dark')).toBe(false)
  expect(listener).toHaveBeenCalledOnce()
  expect(storage.getItem(THEME_KEY)).toBe('light')
  const reloaded = createThemeStore(storage, media, document.createElement('html'))
  expect(reloaded.getSnapshot()).toBe('light')
})

test('with no saved choice a change of the system preference is followed', () => {
  const media = fakeMedia(false)
  const store = createThemeStore(memoryStorage(), media, root)
  store.subscribe(() => {})
  media.change(true)
  expect(root.classList.contains('dark')).toBe(true)
})
