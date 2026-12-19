import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import axe from 'axe-core'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { routes } from './router'

const me = vi.hoisted(() => ({
  current: {
    id: 'u0',
    nickname: 'bia',
    roles: ['STUDENT'],
    courseId: null,
    about: null,
    bio: null,
  } as Record<string, unknown>,
}))
const auth = vi.hoisted(() => ({
  current: {} as Record<string, unknown>,
  signinRedirect: vi.fn(),
  signoutRedirect: vi.fn(),
}))
vi.mock('react-oidc-context', () => ({ useAuth: () => auth.current }))
vi.mock('@/api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: me.current }) }))
vi.mock('@/api/generated/hooks/useListCourses', () => ({
  useListCourses: () => {
    areaCalls()
    return { data: [], error: null, isPending: false, refetch: vi.fn() }
  },
}))
const areaCalls = vi.hoisted(() => vi.fn(() => ({ unwrap: () => Promise.resolve([]) })))
vi.mock('@/api/generated/clients/listCourses', () => ({ listCourses: areaCalls }))
vi.mock('@/api/generated/clients/listPendingIdentityDeletions', () => ({
  listPendingIdentityDeletions: () => {
    areaCalls()
    return { unwrap: () => Promise.resolve({ items: [] }) }
  },
}))
vi.mock('@/features/feed/feed', () => ({
  useFeed: () => ({
    data: { pages: [{ items: [], nextCursor: null }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }),
}))
vi.mock('@/features/moderation/reportQueue', () => ({
  useReportQueue: () => ({
    data: { pages: [{ items: [], nextCursor: null }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }),
}))
vi.mock('@/features/comments/comments', () => ({
  useComments: () => ({
    data: { pages: [{ items: [], nextCursor: null }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }),
}))
vi.mock('@/features/comments/sendComment', () => ({
  useSendComment: () => ({ pending: false, send: vi.fn() }),
}))
// the vote is the subject of VoteBox.test.tsx; here it only needs to exist
vi.mock('@/features/votes/votes', () => ({
  useVote: () => ({ pending: false, put: vi.fn(), remove: vi.fn(), reload: vi.fn() }),
}))
vi.mock('@/api/generated/hooks/useGetPost', () => ({
  useGetPost: () => ({
    data: {
      id: 'abc',
      categoryId: 'c',
      title: 'Um post',
      body: 'corpo',
      author: { id: 'u', nickname: 'ana' },
      score: 1,
      myVote: 0,
      status: 'ACTIVE',
      createdAt: new Date().toISOString(),
      editedAt: null,
      attachments: [],
      commentCount: 0,
    },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }),
}))
vi.mock('@/features/notifications/notifications', () => ({
  useNotifications: () => ({
    data: { pages: [{ items: [], nextCursor: null }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }),
  useReadNotification: () => vi.fn(),
  useReadAllNotifications: () => ({ pending: false, readAll: vi.fn() }),
}))
vi.mock('@/features/settings/emailPreferences', () => ({
  useEmailPreferences: () => ({
    data: { enabled: true, types: [{ type: 'REPLY', enabled: true }] },
    error: null,
    isPending: false,
    refetch: vi.fn(),
  }),
  useGlobalEmailSwitch: () => ({ pending: false, set: vi.fn() }),
  useTypeEmailSwitch: () => ({ pending: false, set: vi.fn() }),
  emailPreferencesQueryOptions: vi.fn(),
}))
vi.mock('@/api/generated/hooks/useListCategories', () => ({ useListCategories: () => ({ data: [] }) }))
vi.mock('@/api/generated/hooks/useGetUnreadNotificationCount', () => ({
  useGetUnreadNotificationCount: () => ({ data: { count: 0 } }),
}))

beforeEach(() => {
  areaCalls.mockClear()
  auth.signinRedirect.mockReset()
  auth.signoutRedirect.mockReset()
  me.current = { id: 'u0', nickname: 'bia', roles: ['STUDENT'], courseId: null, about: null, bio: null }
  auth.current = {
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    error: undefined,
    signinRedirect: auth.signinRedirect,
    signoutRedirect: auth.signoutRedirect,
  }
})

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  const view = render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { router, ...view }
}

test('criterion 1 - /settings is Configurações with its Email box, and the nav leads there', async () => {
  renderAt('/')
  await userEvent.click(await screen.findByRole('link', { name: 'Configurações' }))
  expect(await screen.findByRole('heading', { level: 1, name: 'Configurações' })).toBeTruthy()
  expect(screen.getByRole('region', { name: 'Email' })).toBeTruthy()
})

test('criterion 9 - a visitor with no login is sent to the login from /settings', async () => {
  auth.current = { ...auth.current, isAuthenticated: false }
  renderAt('/settings')
  await waitFor(() => expect(auth.signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/settings' } }))
  expect(screen.queryByRole('heading', { name: 'Configurações' })).toBeNull()
})

test('/notifications is the Notifications screen and no longer a placeholder', async () => {
  renderAt('/notifications')
  expect(await screen.findByRole('heading', { name: 'Notificações' })).toBeTruthy()
  expect(await screen.findByText('Nenhuma notificação')).toBeTruthy()
  expect(screen.queryByText('Em construção')).toBeNull()
})

test('/search is the Search screen and no longer a placeholder', async () => {
  renderAt('/search')
  expect(await screen.findByRole('searchbox', { name: 'Buscar posts' })).toBeTruthy()
  expect(screen.queryByText('Em construção')).toBeNull()
})

test('/new is the Create post screen and no longer a placeholder', async () => {
  renderAt('/new')
  expect(await screen.findByRole('heading', { name: 'Novo post' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Publicar' })).toBeTruthy()
  expect(screen.queryByText('Em construção')).toBeNull()
})

test('/ is the Feed, titled "Início" and no longer a placeholder', async () => {
  renderAt('/')
  expect(await screen.findByRole('heading', { name: 'Início' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Todas' })).toBeTruthy()
  expect(screen.queryByText('Em construção')).toBeNull()
})

test('/posts/:postId is the Post screen, titled "Post", and no longer a placeholder', async () => {
  renderAt('/posts/abc')
  expect(await screen.findByRole('heading', { name: 'Um post' })).toBeTruthy()
  expect(screen.getByRole('link', { name: 'Voltar ao feed' })).toBeTruthy()
  expect(screen.queryByText('Em construção')).toBeNull()
})

test('a visitor with no login is sent to the login before any page, /posts/:postId included', async () => {
  auth.current = { ...auth.current, isAuthenticated: false }
  renderAt('/posts/abc')
  await waitFor(() => expect(auth.signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/posts/abc' } }))
  expect(screen.queryByRole('heading', { name: 'Post' })).toBeNull()
})

test.each([
  ['STUDENT', '/admin', false],
  ['STUDENT', '/moderation', false],
  ['MODERATOR', '/moderation', true],
  ['MODERATOR', '/admin', false],
  ['ADMIN', '/moderation', true],
  ['ADMIN', '/admin', true],
])('%s on %s: open is %s', async (role, path, open) => {
  me.current = { nickname: 'x', roles: [role] }
  renderAt(path)
  const heading = { name: path === '/moderation' ? 'Moderação' : 'Admin', level: 1 }
  if (open) {
    expect(await screen.findByRole('heading', heading)).toBeTruthy()
    expect(screen.queryByText('403')).toBeNull()
  } else {
    expect(await screen.findByText('403')).toBeTruthy()
    expect(screen.queryByRole('heading', heading)).toBeNull()
  }
})

const AREA = ['/admin', '/admin/category', '/admin/course', '/admin/exclusion']

test.each(AREA)(
  'web-admin criterion 3 - a MODERATOR on %s gets the admin-only page and no call',
  async (path) => {
    me.current = { ...me.current, roles: ['STUDENT', 'MODERATOR'] }
    renderAt(path)
    expect(await screen.findByText(/Esta área é só para administradores/)).toBeTruthy()
    expect(areaCalls).not.toHaveBeenCalled()
  },
)

test('web-admin criterion 4 - /admin is titled "Admin" and only links to the three areas', async () => {
  me.current = { ...me.current, roles: ['ADMIN'] }
  renderAt('/admin')
  const links = await screen.findByRole('navigation', { name: 'Áreas de administração' })
  expect(screen.getByRole('heading', { name: 'Admin', level: 1 })).toBeTruthy()
  expect([...links.querySelectorAll('a')].map((a) => [a.textContent, a.getAttribute('href')])).toEqual([
    ['Exclusões', '/admin/exclusion'],
    ['Categorias', '/admin/category'],
    ['Cursos', '/admin/course'],
  ])
  expect(screen.queryByRole('link', { name: 'Voltar' })).toBeNull()
})

test.each(AREA.slice(1))('web-admin criterion 6 - the back arrow of %s goes to /admin', async (path) => {
  me.current = { ...me.current, roles: ['ADMIN'] }
  const { router } = renderAt(path)
  const back = await screen.findByRole('link', { name: 'Voltar' })
  // shown on a phone, hidden only from lg
  expect(back.className.split(' ')).not.toContain('hidden')
  expect(back.className.split(' ')).toContain('md:hidden')
  await userEvent.click(back)
  await waitFor(() => expect(router.state.location.pathname).toBe('/admin'))
})

test('/admin asks for ADMIN and /moderation for MODERATOR or ADMIN, each its own text', async () => {
  const admin = renderAt('/admin')
  expect(await screen.findByText(/Esta área é só para administradores/)).toBeTruthy()
  admin.unmount()
  renderAt('/moderation')
  expect(await screen.findByText(/Esta área é só para moderadores e administradores/)).toBeTruthy()
})

test('an unknown path is the 404 page, still behind the login', async () => {
  renderAt('/nada/aqui')
  expect(await screen.findByText('404')).toBeTruthy()
  auth.current = { ...auth.current, isAuthenticated: false }
  renderAt('/nada/aqui')
  await waitFor(() => expect(auth.signinRedirect).toHaveBeenCalled())
})

test('/profile shows the nickname and roles and "Sair" ends the session at the identity provider', async () => {
  me.current = { ...me.current, roles: ['STUDENT', 'MODERATOR'] }
  renderAt('/profile')
  expect(await screen.findByText('MODERATOR')).toBeTruthy()
  expect(screen.getByText('STUDENT')).toBeTruthy()
  expect(screen.getAllByText('@bia').length).toBeGreaterThan(0)
  await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
  expect(auth.signoutRedirect).toHaveBeenCalledOnce()
})

test.each([
  ['MODERATOR', true],
  ['ADMIN', true],
  ['STUDENT', false],
])(
  'web-moderation criterion 2 - %s sees the link "Fila de moderação" in the profile: %s',
  async (role, sees) => {
    me.current = { ...me.current, roles: [role] }
    renderAt('/profile')
    await screen.findByRole('button', { name: 'Sair' })
    const link = screen.queryByRole('link', { name: 'Fila de moderação' })
    expect(link !== null).toBe(sees)
    if (link) expect(link.getAttribute('href')).toBe('/moderation')
  },
)

test.each(['/', '/profile'])(
  'axe finds no critical or serious violation on %s (contrast is checked in the browser)',
  async (path) => {
    const { container } = renderAt(path)
    await screen.findByRole('heading', { level: 1 })
    const result = await axe.run(container, {
      rules: { 'color-contrast': { enabled: false }, region: { enabled: false } },
    })
    expect(result.violations.filter((v) => v.impact === 'critical' || v.impact === 'serious')).toEqual([])
  },
)

test.each(['/nada', '/admin'])(
  'axe finds no critical or serious violation on the %s problem page',
  async (path) => {
    const { container } = renderAt(path)
    await screen.findByRole('heading', { level: 1 })
    const result = await axe.run(container, {
      rules: { 'color-contrast': { enabled: false }, region: { enabled: false } },
    })
    expect(result.violations.filter((v) => v.impact === 'critical' || v.impact === 'serious')).toEqual([])
  },
)
