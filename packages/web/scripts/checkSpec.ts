import { readFileSync } from 'node:fs'
import { findOperationIdProblems } from './specCheck.ts'

const spec = JSON.parse(readFileSync(new URL('../../api/openapi.json', import.meta.url), 'utf8'))
const problems = findOperationIdProblems(spec)
if (problems.length > 0) {
  console.error(`openapi.json cannot generate the client:\n- ${problems.join('\n- ')}`)
  process.exit(1)
}
