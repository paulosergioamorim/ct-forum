import { createMemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { configureClient } from '@/api/client'
import { getEmailPreferencesQueryKey } from '@/api/generated/hooks/useGetEmailPreferences'
import { getPostQueryKey } from '@/api/generated/hooks/useGetPost'
import { queryClient } from '@/lib/queryClient'
import { adminCategoryLoader, feedLoader, postLoader, settingsLoader } from './loaders'

const session = vi.hoisted(() => ({ signedIn: true }))
vi.mock('@/features/auth', async (original) => ({
  ...(await original<typeof import('@/features/auth')>()),
  signedIn: () => Promise.resolve(session.signedIn),
}))

const fetchMock = vi.fn<typeof fetch>()
const answers = new Map<string, () => Promise<Response>>()

function json(body: unknown, status = 200) {
  const type = status < 400 ? 'application/json' : 'application/problem+json'
  return () =>
    Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } }))
}

function asked() {
  return fetchMock.mock.calls.map(([request]) => new URL((request as Request).url).pathname)
}

beforeEach(() => {
  session.signedIn = true
  queryClient.clear()
  answers.clear()
  answers.set('/api/v1/categories', json([]))
  answers.set('/api/v1/courses', json([]))
  answers.set('/api/v1/me', json({ id: 'u', nickname: 'bia', roles: ['STUDENT'] }))
  fetchMock.mockImplementation((request) => {
    const path = new URL((request as Request).url).pathname
    return answers.get(path)?.() ?? json({ status: 404, title: 'Not Found', detail: path }, 404)()
  })
  vi.stubGlobal('fetch', fetchMock)
  configureClient({ accessToken: async () => 'tok', restartLogin: vi.fn(), accountDeleted: vi.fn() })
})

afterEach(() => {
  fetchMock.mockReset()
  vi.unstubAllGlobals()
})

function routerOf(path: string, loader: Parameters<typeof createMemoryRouter>[0][number]['loader']) {
  return createMemoryRouter([{ path: '/' }, { path, loader }], { initialEntries: ['/'] })
}

test('without a stored user a loader asks the API for nothing', async () => {
  session.signedIn = false
  const router = routerOf('/', feedLoader)
  await router.navigate('/?sort=top')
  expect(fetchMock).not.toHaveBeenCalled()
})

test('the navigation ends only after the post is answered, and the page finds it in the cache', async () => {
  let answer = () => {}
  const post = { id: 'abc', title: 'Um post' }
  answers.set('/api/v1/posts/abc', () => new Promise((resolve) => (answer = () => resolve(json(post)()))))
  const router = routerOf('/posts/:postId', postLoader)

  const navigation = router.navigate('/posts/abc')
  await vi.waitFor(() => expect(asked()).toContain('/api/v1/posts/abc'))
  expect(router.state.navigation.state).toBe('loading')

  answer()
  await navigation
  expect(router.state.location.pathname).toBe('/posts/abc')
  expect(queryClient.getQueryData(getPostQueryKey({ path: { id: 'abc' } }))).toMatchObject(post)
})

test('the navigation to /settings ends with the email preferences in the cache', async () => {
  const preferences = { enabled: true, types: [{ type: 'REPLY', enabled: false }] }
  answers.set('/api/v1/me/email-preferences', json(preferences))
  const router = routerOf('/settings', settingsLoader)

  await router.navigate('/settings')

  expect(queryClient.getQueryData(getEmailPreferencesQueryKey())).toEqual(preferences)
})

test('a post the API refuses does not break the navigation: the page shows the refusal itself', async () => {
  const router = routerOf('/posts/:postId', postLoader)
  await router.navigate('/posts/missing')
  expect(router.state.location.pathname).toBe('/posts/missing')
  expect(router.state.errors).toBeNull()
})

test('a student on an admin screen is not asked for admin data', async () => {
  const router = routerOf('/admin/category', adminCategoryLoader)
  await router.navigate('/admin/category')
  expect(asked()).toContain('/api/v1/me')
  expect(asked()).not.toContain('/api/v1/categories')
  expect(asked()).not.toContain('/api/v1/courses')
})

test('an admin on an admin screen has the lists before the screen opens', async () => {
  answers.set('/api/v1/me', json({ id: 'u', nickname: 'ana', roles: ['ADMIN'] }))
  const router = routerOf('/admin/category', adminCategoryLoader)
  await router.navigate('/admin/category')
  expect(asked()).toEqual(expect.arrayContaining(['/api/v1/categories', '/api/v1/courses']))
})
