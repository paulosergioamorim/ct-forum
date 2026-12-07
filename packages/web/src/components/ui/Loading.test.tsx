// @vitest-environment node
import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'

const css = readFileSync(new URL('../../index.css', import.meta.url), 'utf8')

test('the loading text is hidden for the first 200 ms and then shown, so a quick wait never flashes it', () => {
  expect(css).toMatch(
    /\.loading-delay\s*\{[^}]*opacity:\s*0;[^}]*animation:\s*loading-delay-show 0s 200ms forwards/,
  )
  expect(css).toMatch(/@keyframes loading-delay-show\s*\{\s*to\s*\{\s*opacity:\s*1/)
})
