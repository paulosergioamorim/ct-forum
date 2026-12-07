// @vitest-environment node
import { readdirSync, readFileSync } from 'node:fs'
import { expect, test } from 'vitest'

const ALLOWED = ['api', 'components', 'features', 'hooks', 'layouts', 'lib', 'pages']

test('src holds only the folders of the layout in CLAUDE.md', () => {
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
