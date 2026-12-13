import * as z from 'zod/mini'

type Issue = {
  code: string
  path?: readonly PropertyKey[]
  input?: unknown
  minimum?: unknown
  maximum?: unknown
}
type Sentence = string | ((issue: Issue) => string)

/** The sentence for each kind of issue (`too_small`, `too_big`, `invalid_type`...) of each field. */
export type Sentences = Record<string, Partial<Record<string, Sentence>>>

/**
 * The `error` option of a resolver: the pt-BR sentence of a field's issue. An issue it does not name
 * keeps the schema's own message. A sentence may be a function so the number it says is the schema's
 * (`issue.maximum`), never a second copy of the limit.
 */
export function sentencesOf(sentences: Sentences) {
  return (issue: Issue): string | undefined => {
    const field = String(issue.path?.[0])
    const sentence = sentences[field]?.[issue.code]
    return typeof sentence === 'function' ? sentence(issue) : sentence
  }
}

type Limits = { min?: number; max?: number }

const PROBE = 'x'.repeat(1_000_000)

/**
 * The shortest and the longest text a string schema accepts (`min` is absent when "" passes), read
 * from the schema's own issues so a counter or a sentence never holds a second copy of the limit.
 */
export function lengthLimitsOf(schema: z.ZodMiniType): Limits {
  const issues = (text: string) => z.safeParse(schema, text).error?.issues ?? []
  const tooSmall = issues('').find((issue) => issue.code === 'too_small')
  const tooBig = issues(PROBE).find((issue) => issue.code === 'too_big')
  const limits: Limits = {}
  if (tooSmall) limits.min = Number(tooSmall.minimum)
  if (tooBig) limits.max = Number(tooBig.maximum)
  return limits
}

/** The longest text a string schema accepts, for a counter; a schema with no maximum is a mistake. */
export function maxLengthOf(schema: z.ZodMiniType): number {
  const { max } = lengthLimitsOf(schema)
  if (max === undefined) throw new Error('the schema has no maximum length')
  return max
}
