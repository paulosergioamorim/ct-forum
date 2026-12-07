import * as z from 'zod/mini'

const schema = z.object({
  VITE_OIDC_AUTHORITY: z.url(),
  /** Where the API is, host only (the generated client adds `/api/v1/...`). Fixed when `vite build` runs. */
  VITE_BACKEND_URL: z.url({ protocol: /^https?$/ }),
})

export type Env = z.infer<typeof schema>

export function parseEnv(raw: Record<string, unknown>): Env {
  const result = schema.safeParse(raw)
  if (result.success)
    return { ...result.data, VITE_BACKEND_URL: result.data.VITE_BACKEND_URL.replace(/\/+$/, '') }
  const problems = result.error.issues.map((issue) => `${issue.path.join('.')}: ${issue.message}`)
  throw new Error(`Invalid environment variables (see .env.development):\n${problems.join('\n')}`)
}

export const env = parseEnv(import.meta.env)
