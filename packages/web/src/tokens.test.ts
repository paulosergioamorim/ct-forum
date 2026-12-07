// @vitest-environment node
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from 'vitest'

const css = readFileSync(new URL('./index.css', import.meta.url), 'utf8')

function block(selector: string) {
  const start = css.indexOf(`${selector} {`)
  return css.slice(start, css.indexOf('}', start))
}

const light = {
  background: '#f0e6dc',
  card: '#ffffff',
  foreground: '#1a1a1b',
  'muted-foreground': '#6e5a4e',
  primary: '#ff8f66',
  'primary-foreground': '#1a1a1b',
}
const dark = {
  background: '#0d0907',
  card: '#1a1a1b',
  foreground: '#f0e6dc',
  'muted-foreground': '#b8a99c',
  primary: '#ff9a6e',
  'primary-foreground': '#0d0907',
}

test('the light theme holds the prototype colours', () => {
  for (const [name, value] of Object.entries(light)) expect(block(':root')).toContain(`--${name}: ${value};`)
})

test('the dark theme holds the prototype colours', () => {
  for (const [name, value] of Object.entries(dark)) expect(block('.dark')).toContain(`--${name}: ${value};`)
})

test('the fonts are Space Grotesk and Space Mono', () => {
  expect(css).toMatch(/--font-sans: ["']Space Grotesk["']/)
  expect(css).toMatch(/--font-mono: ["']Space Mono["']/)
})

function sourceFiles(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name)
    if (entry.isDirectory()) return entry.name === 'generated' ? [] : sourceFiles(path)
    return path.endsWith('.tsx') ? [path] : []
  })
}

test('no component writes a colour literal', () => {
  const offenders = sourceFiles(new URL('.', import.meta.url).pathname).filter((file) =>
    /#[0-9a-fA-F]{3,8}\b/.test(readFileSync(file, 'utf8')),
  )
  expect(offenders).toEqual([])
})
