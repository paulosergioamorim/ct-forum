// @vitest-environment node
import { readdirSync } from 'node:fs'
import { expect, test } from 'vitest'

const ALLOWED = ['api', 'auth', 'components', 'features', 'hooks', 'layouts', 'lib', 'pages']

test('src holds only the folders of the layout in CLAUDE.md', () => {
  const folders = readdirSync(new URL('.', import.meta.url), { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => entry.name)
  expect(folders.filter((name) => !ALLOWED.includes(name))).toEqual([])
})
