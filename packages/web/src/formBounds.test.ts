// @vitest-environment node
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from 'vitest'

function sourceFiles(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name)
    if (entry.isDirectory()) return entry.name === 'generated' ? [] : sourceFiles(path)
    return /\.tsx?$/.test(path) && !/\.test\.tsx?$/.test(path) ? [path] : []
  })
}

const root = new URL('.', import.meta.url).pathname
const hand = /validatePost|validateComment|checkPostEdit|checkCommentEdit|validReason/
// the limits of the API's text fields: they come from the generated schemas, never from a literal (AD-081)
const bounds = /\b(150|5000|10000)\b/
// the minimum of a text field written as a length test (`q.length < 2`)
const shortLength = /\.length\s*<\s*[23]\b/
// 300 is also an HTTP status, so it is only looked for where the reason and the report details live
const reasonAndDetails = /features\/(moderation|reports)\//
const threeHundred = /\b300\b/

test('criterion 37 - no hand-written validator and no copy of a text limit outside the generated schemas', () => {
  const offenders = sourceFiles(root).filter((file) => {
    const text = readFileSync(file, 'utf8')
    return (
      hand.test(text) ||
      bounds.test(text) ||
      shortLength.test(text) ||
      (reasonAndDetails.test(file) && threeHundred.test(text))
    )
  })
  expect(offenders.map((file) => file.slice(root.length))).toEqual([])
})
