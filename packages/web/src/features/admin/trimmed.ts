import * as z from 'zod/mini'

/** A text field read without the blanks around it, as it is then sent. */
export function trimmed<Output>(schema: z.ZodMiniType<Output, string | null | undefined>) {
  // a schema that also takes null or nothing still takes the text the field gives
  const text = schema as z.ZodMiniType<Output, string>
  return z.pipe(z.string().check(z.trim()), text)
}
