import { expect, type Page, test } from '@playwright/test'
import { loginAs, stubProblem } from './support'

type Stub = {
  id: string
  type: 'REPLY' | 'MENTION'
  sourceType: 'POST' | 'COMMENT'
  replyTo: 'POST' | 'COMMENT' | null
  status: 'ACTIVE' | 'REMOVED_BY_MODERATOR'
  actor: string | null
  preview: string | null
  read: boolean
}

const MINUTES_AGO = 9 * 60_000

function stubbed(): Stub[] {
  return [
    {
      id: 'n1',
      type: 'REPLY',
      sourceType: 'COMMENT',
      replyTo: 'POST',
      status: 'ACTIVE',
      actor: 'rafa_lima',
      preview: 'Tenho as da turma da manhã, em PDF.',
      read: false,
    },
    {
      id: 'n2',
      type: 'REPLY',
      sourceType: 'COMMENT',
      replyTo: 'COMMENT',
      status: 'ACTIVE',
      actor: 'marina_s',
      preview: 'Cobre sim, basta ter o início da lista 4!',
      read: false,
    },
    {
      id: 'n3',
      type: 'MENTION',
      sourceType: 'COMMENT',
      replyTo: null,
      status: 'ACTIVE',
      actor: 'prof_helena',
      preview: '@student vale conferir a monitoria.',
      read: false,
    },
    {
      id: 'n4',
      type: 'REPLY',
      sourceType: 'COMMENT',
      replyTo: 'POST',
      status: 'ACTIVE',
      actor: 'joao.dev',
      preview: 'Boa pergunta!',
      read: true,
    },
    {
      id: 'n5',
      type: 'MENTION',
      sourceType: 'COMMENT',
      replyTo: null,
      status: 'REMOVED_BY_MODERATOR',
      actor: null,
      preview: null,
      read: true,
    },
  ]
}

/** The notification routes, answered from `items` the way the API does: marking changes what the next list says. */
async function stubNotifications(page: Page, items: Stub[]) {
  const response = (item: Stub) => ({
    id: item.id,
    type: item.type,
    sourceType: item.sourceType,
    sourceId: `s-${item.id}`,
    postId: `p-${item.id}`,
    actor: item.actor ? { id: `u-${item.actor}`, nickname: item.actor } : null,
    preview: item.preview,
    replyTo: item.replyTo,
    status: item.status,
    createdAt: new Date(Date.now() - MINUTES_AGO).toISOString(),
    read: item.read,
  })
  await page.route(/\/api\/v1\/notifications(\?.*)?$/, (route) => {
    const unreadOnly = new URL(route.request().url()).searchParams.get('unread') === 'true'
    const shown = items.filter((item) => !unreadOnly || !item.read)
    return route.fulfill({ json: { items: shown.map(response), nextCursor: null } })
  })
  await page.route(/\/api\/v1\/notifications\/unread-count$/, (route) =>
    route.fulfill({ json: { count: items.filter((item) => !item.read).length } }),
  )
  await page.route(/\/api\/v1\/notifications\/([^/]+)\/read$/, (route) => {
    const id = route.request().url().split('/').at(-2)
    for (const item of items) if (item.id === id) item.read = true
    return route.fulfill({ status: 204 })
  })
  await page.route(/\/api\/v1\/notifications\/read-all$/, (route) => {
    for (const item of items) item.read = true
    return route.fulfill({ status: 204 })
  })
}

test('the bell opens the list, an unread card opens its post and the bell goes down by one', async ({
  page,
}) => {
  await stubNotifications(page, stubbed())
  await loginAs(page, 'student')

  await page.getByRole('link', { name: 'Notificações, 3 não lidas' }).first().click()
  await expect(page.getByRole('heading', { name: 'Notificações' })).toBeVisible()
  await expect(page.getByText('@rafa_lima respondeu ao seu post')).toBeVisible()
  await expect(page.getByText('@marina_s respondeu ao seu comentário')).toBeVisible()
  await expect(page.getByText('@prof_helena mencionou você em um comentário')).toBeVisible()
  await expect(page.getByText('Alguém mencionou você em um comentário')).toBeVisible()
  await expect(page.getByText('[conteúdo removido]')).toBeVisible()
  await expect(page.getByText('nova', { exact: true })).toHaveCount(3)

  await page.getByRole('link', { name: /@rafa_lima respondeu/ }).click()
  await expect(page).toHaveURL(/\/posts\/p-n1$/)

  await page.goBack()
  await expect(page.getByText('nova', { exact: true })).toHaveCount(2)
  // on a phone the screen draws its own top bar, so the bell with the count is only in the desktop header
  if (test.info().project.name === 'desktop') {
    await expect(page.getByRole('link', { name: 'Notificações, 2 não lidas' })).toBeVisible()
  }
})

test('the tab "Não lidas" narrows the list and "Marcar todas" reads everything', async ({ page }) => {
  await stubNotifications(page, stubbed())
  await loginAs(page, 'student')
  await page.goto('/notifications')

  await page.getByRole('button', { name: 'Não lidas (3)' }).click()
  await expect(page.getByText('@rafa_lima respondeu ao seu post')).toBeVisible()
  await expect(page.getByText('@joao.dev respondeu ao seu post')).toBeHidden()
  await expect(page.getByText('nova', { exact: true })).toHaveCount(3)

  await page.getByRole('button', { name: /Marcar\s*todas/ }).click()
  await expect(page.getByText('Tudo em dia')).toBeVisible()
  await expect(page.getByText('Nenhuma notificação não lida.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Não lidas (0)' })).toBeVisible()
  await expect(page.getByRole('button', { name: /Marcar\s*todas/ })).toBeDisabled()

  await page.getByRole('button', { name: 'Todas', exact: true }).click()
  await expect(page.getByText('@joao.dev respondeu ao seu post')).toBeVisible()
  await expect(page.getByText('nova', { exact: true })).toHaveCount(0)
})

test('a refused "Marcar todas" is a toast and leaves the cards as they were', async ({ page }) => {
  await stubNotifications(page, stubbed())
  await stubProblem(page, /\/api\/v1\/notifications\/read-all$/, 'POST', 403, 'user_banned')
  await loginAs(page, 'student')
  await page.goto('/notifications')

  await page.getByRole('button', { name: /Marcar\s*todas/ }).click()
  await expect(page.locator('[data-sonner-toast]')).toContainText('user_banned')
  await expect(page.getByText('nova', { exact: true })).toHaveCount(3)
})
