import { expect, type Locator, type Page } from '@playwright/test'

/** The dev users of the local Keycloak realm; the password is the user name. */
export async function loginAs(page: Page, user: 'student' | 'moderator' | 'admin') {
  await page.goto('/')
  await page.locator('#username').fill(user)
  await page.locator('#password').fill(user)
  await page.locator('#kc-login').click()
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
}

/** Opens, from the feed, the first post whose page shows `wanted`; fails when none of the first ten does. */
export async function openPostShowing(page: Page, wanted: (page: Page) => Locator) {
  await page.goto('/')
  const links = page.locator('a[href^="/posts/"]')
  await expect(links.first()).toBeVisible()
  const hrefs = await links.evaluateAll((anchors) => anchors.map((a) => a.getAttribute('href') ?? ''))
  for (const href of [...new Set(hrefs)].slice(0, 10)) {
    await page.goto(href)
    const shown = await wanted(page)
      .waitFor({ timeout: 3000 })
      .then(() => true)
      .catch(() => false)
    if (shown) return
  }
  throw new Error('No post in the feed shows what this test needs')
}

/** Answers every request that matches with a problem+json of `status`, as the API does. */
export async function stubProblem(
  page: Page,
  url: RegExp,
  method: string,
  status: number,
  code: string,
  headers: Record<string, string> = {},
) {
  await page.route(url, (route) => {
    if (route.request().method() !== method) return route.fallback()
    return route.fulfill({
      status,
      // the real API exposes Retry-After to the SPA's origin (CorsConfig); a stub has to do the same
      headers: {
        'content-type': 'application/problem+json',
        'access-control-expose-headers': 'Retry-After',
        ...headers,
      },
      body: JSON.stringify({ status, title: code, code, detail: code }),
    })
  })
}
