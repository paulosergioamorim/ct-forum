// @vitest-environment node
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from 'vitest'

const allowed = ['lib/notify.ts', 'components/ui/Toaster.tsx']

function sourceFiles(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name)
    if (entry.isDirectory()) return entry.name === 'generated' ? [] : sourceFiles(path)
    return /\.tsx?$/.test(path) && !/\.test\.tsx?$/.test(path) ? [path] : []
  })
}

test('criterion 1 - only notify and the Toaster import sonner', () => {
  const root = new URL('..', import.meta.url).pathname
  const importers = sourceFiles(root)
    .filter((file) => /from 'sonner'/.test(readFileSync(file, 'utf8')))
    .map((file) => file.slice(root.length))
  expect(importers.sort()).toEqual([...allowed].sort())
})
