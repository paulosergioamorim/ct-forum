// @vitest-environment node
import { readdirSync, readFileSync } from 'node:fs'
import { expect, test } from 'vitest'

const ALLOWED = ['api', 'components', 'features', 'hooks', 'layouts', 'lib', 'pages']

test('src holds only the folders of the layout in AGENTS.md', () => {
  const folders = readdirSync(new URL('.', import.meta.url), { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => entry.name)
  expect(folders.filter((name) => !ALLOWED.includes(name))).toEqual([])
})

test('every feature folder has its boundary rule in .fallowrc.json', () => {
  const features = readdirSync(new URL('./features', import.meta.url), { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => `features/${entry.name}`)
  const config = JSON.parse(readFileSync(new URL('../.fallowrc.json', import.meta.url), 'utf8'))
  const ruled = config.boundaries.rules.map((rule: { from: string }) => rule.from)
  expect(features.filter((name) => !ruled.includes(name))).toEqual([])
})

test('the address of the API is written only in .env files, never in code or in vite.config.ts', () => {
  const offenders: string[] = []
  const walk = (dir: URL) => {
    for (const entry of readdirSync(dir, { withFileTypes: true })) {
      const url = new URL(entry.name + (entry.isDirectory() ? '/' : ''), dir)
      if (entry.isDirectory()) {
        if (entry.name !== 'generated') walk(url)
      } else if (/\.(ts|tsx)$/.test(entry.name) && !/\.test\.tsx?$/.test(entry.name)) {
        if (/localhost:8080/.test(readFileSync(url, 'utf8'))) offenders.push(url.pathname)
      }
    }
  }
  walk(new URL('.', import.meta.url))
  const config = readFileSync(new URL('../vite.config.ts', import.meta.url), 'utf8')
  if (/localhost:8080|proxy/.test(config)) offenders.push('vite.config.ts')
  expect(offenders).toEqual([])
})
