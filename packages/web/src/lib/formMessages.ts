type Issue = { code: string; path?: readonly PropertyKey[]; minimum?: unknown; maximum?: unknown }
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
