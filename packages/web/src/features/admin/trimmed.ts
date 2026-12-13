import * as z from 'zod/mini'

/** A text field read without the blanks around it, as it is then sent. */
export function trimmed<Schema extends z.ZodMiniType<unknown, string>>(schema: Schema) {
  return z.pipe(z.string().check(z.trim()), schema)
}
