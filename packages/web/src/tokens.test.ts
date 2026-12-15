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
  background: '#ffffff',
  muted: '#f6f8fa',
  foreground: '#1f2328',
  'muted-foreground': '#59636e',
  border: '#d1d9e0',
  primary: '#0969da',
  accent: '#0969da',
  destructive: '#cf222e',
}
const dark = {
  background: '#0d1117',
  muted: '#151b23',
  foreground: '#f0f6fc',
  'muted-foreground': '#9198a1',
  border: '#3d444d',
  primary: '#1f6feb',
  accent: '#4493f8',
  destructive: '#f85149',
}

test('AD-102 - the light theme holds the Primer colours', () => {
  for (const [name, value] of Object.entries(light)) expect(block(':root')).toContain(`--${name}: ${value};`)
})

test('AD-102 - the dark theme holds the Primer colours', () => {
  for (const [name, value] of Object.entries(dark)) expect(block('.dark')).toContain(`--${name}: ${value};`)
})

test('AD-102 - the fonts are the ones of the system, and none is fetched', () => {
  expect(css).toMatch(/--font-sans:\s*system-ui,/)
  expect(css).toMatch(/--font-mono:\s*ui-monospace,/)
  expect(readFileSync(new URL('../index.html', import.meta.url), 'utf8')).not.toContain(
    'fonts.googleapis.com',
  )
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
