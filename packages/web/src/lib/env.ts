import * as z from 'zod/mini'

const schema = z.object({
  VITE_OIDC_AUTHORITY: z.url(),
})

export type Env = z.infer<typeof schema>

export function parseEnv(raw: Record<string, unknown>): Env {
  const result = schema.safeParse(raw)
  if (result.success) return result.data
  const problems = result.error.issues.map((issue) => `${issue.path.join('.')}: ${issue.message}`)
  throw new Error(`Invalid environment variables (see .env.development):\n${problems.join('\n')}`)
}

export const env = parseEnv(import.meta.env)
