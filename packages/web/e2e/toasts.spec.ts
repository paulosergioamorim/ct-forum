import { expect, test } from '@playwright/test'
import { loginAs, openPostShowing, stubProblem } from './support'

const TOAST = '[data-sonner-toast]'

test('a toast is announced politely, goes away by itself and closes with its X', async ({ page }) => {
  await loginAs(page, 'moderator')
  await openPostShowing(page, (p) => p.getByRole('button', { name: 'Voto positivo' }).first())
  await stubProblem(page, /\/api\/v1\/posts\/[^/]+\/vote$/, 'PUT', 429, 'rate_limited', {
    'Retry-After': '9',
  })

  await page.getByRole('button', { name: 'Voto positivo' }).first().click()
  const toast = page.locator(TOAST)
  await expect(toast).toContainText('Muitos votos em pouco tempo. Tente de novo em 9 segundos.')
  await expect(page.locator('section[aria-live="polite"]')).toBeAttached()

  await toast.getByRole('button', { name: 'Close toast' }).click()
  await expect(toast).toBeHidden()

  await page.getByRole('button', { name: 'Voto positivo' }).first().click()
  await expect(toast).toBeVisible()
  await page.mouse.move(0, 0)
  await expect(toast).toBeHidden({ timeout: 10_000 })
})

test('inside the report sheet a refused report is a toast that can be read and closed', async ({ page }) => {
  await loginAs(page, 'moderator')
  await openPostShowing(page, (p) => p.getByRole('button', { name: 'Denunciar' }).first())
  await stubProblem(page, /\/api\/v1\/posts\/[^/]+\/reports$/, 'POST', 409, 'already_reported')

  await page.getByRole('button', { name: 'Denunciar' }).first().click()
  const sheet = page.getByRole('dialog', { name: 'Denunciar' })
  await sheet.getByRole('button', { name: /Spam/ }).click()
  await sheet.getByRole('button', { name: 'Enviar denúncia' }).click()

  const toast = page.locator(TOAST)
  await expect(toast).toContainText('Você já denunciou isto.')
  // `click` fails when another element receives the pointer at the X, which is the bug this test guards
  await toast.getByRole('button', { name: 'Close toast' }).click()
  await expect(toast).toBeHidden()
  await expect(sheet).toBeVisible()

  await sheet.getByRole('button', { name: 'Cancelar' }).click()
  await expect(page.locator('dialog #toasts-layer')).toHaveCount(0)
})

test('inside the delete confirmation a refused delete is a toast that can be read and closed', async ({
  page,
}) => {
  await loginAs(page, 'student')
  await openPostShowing(page, (p) => p.getByRole('button', { name: 'Mais opções do post' }))
  await stubProblem(page, /\/api\/v1\/posts\/[^/]+$/, 'DELETE', 403, 'edit_window_closed')

  await page.getByRole('button', { name: 'Mais opções do post' }).click()
  await page.getByRole('menuitem', { name: 'Apagar' }).click()
  const confirmation = page.getByRole('dialog', { name: 'Apagar este post?' })
  await confirmation.getByRole('button', { name: 'Apagar' }).click()

  const toast = page.locator(TOAST)
  await expect(toast).toBeVisible()
  await toast.getByRole('button', { name: 'Close toast' }).click()
  await expect(toast).toBeHidden()
  await expect(confirmation).toBeVisible()
})
