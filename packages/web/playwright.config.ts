import { defineConfig } from '@playwright/test'

/**
 * End-to-end tests run by hand (`pnpm e2e`) against the local stack that is already up: compose, the API
 * and `pnpm dev`. They are not part of `pnpm check` or of CI, which do not start Keycloak and the API.
 */
export default defineConfig({
  testDir: 'e2e',
  workers: 1,
  use: { baseURL: 'http://localhost:5173', trace: 'retain-on-failure' },
  projects: [
    { name: 'phone', use: { browserName: 'chromium', viewport: { width: 390, height: 844 } } },
    { name: 'desktop', use: { browserName: 'chromium', viewport: { width: 1280, height: 800 } } },
  ],
})
