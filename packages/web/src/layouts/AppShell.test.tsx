import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import axe from 'axe-core'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { notify } from '@/lib/notify'
import { AppShell } from './AppShell'

const me = vi.hoisted(() => ({ nickname: 'student', roles: ['STUDENT'] }))
vi.mock('@/api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: me }) }))
vi.mock('@/api/generated/hooks/useGetUnreadNotificationCount', () => ({
  useGetUnreadNotificationCount: () => ({ data: { count: 3 } }),
}))

beforeEach(() => {
  me.roles = ['STUDENT']
})

function renderAt(path: string) {
  const router = createMemoryRouter(
    [{ element: <AppShell />, children: [{ path: '*', element: <h1>página</h1> }] }],
    {
      initialEntries: [path],
    },
  )
  return render(<RouterProvider router={router} />)
}

const nav = () => within(screen.getByRole('navigation', { name: 'Navegação principal' }))

test('the shell has the five destinations, in order, going to their routes', () => {
  renderAt('/')
  const links = nav().getAllByRole('link')
  expect(links.map((l) => l.getAttribute('aria-label'))).toEqual([
    'Início',
    'Buscar',
    'Criar post',
    'Notificações',
    'Perfil',
  ])
  expect(links.map((l) => l.getAttribute('href'))).toEqual([
    '/',
    '/search',
    '/new',
    '/notifications',
    '/profile',
  ])
})

test('Início is current on / only, never on /posts/abc', () => {
  const { unmount } = renderAt('/')
  expect(nav().getByRole('link', { name: 'Início' }).getAttribute('aria-current')).toBe('page')
  unmount()
  renderAt('/posts/abc')
  expect(nav().getByRole('link', { name: 'Início' }).getAttribute('aria-current')).toBeNull()
})

test('the destination of the route is the current one', () => {
  renderAt('/search')
  expect(nav().getByRole('link', { name: 'Buscar' }).getAttribute('aria-current')).toBe('page')
})

test('the header shows the mark, the theme button, the notifications with their count and the nickname', () => {
  renderAt('/')
  expect(screen.getByText('CT')).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Alternar tema claro e escuro' })).toBeTruthy()
  expect(screen.getByRole('link', { name: 'Notificações, 3 não lidas' })).toBeTruthy()
  expect(screen.getByText('@student')).toBeTruthy()
})

test('axe finds no critical or serious violation (contrast is checked in the browser)', async () => {
  const { container } = renderAt('/')
  const result = await axe.run(container, {
    rules: { 'color-contrast': { enabled: false }, region: { enabled: false } },
  })
  expect(result.violations.filter((v) => v.impact === 'critical' || v.impact === 'serious')).toEqual([])
})

test('post screen (F3) - a route with handle.ownChrome hides the shell header and tab bar on a phone only', () => {
  const router = createMemoryRouter(
    [
      {
        element: <AppShell />,
        children: [
          { path: '/own', handle: { ownChrome: true }, element: <h1>post</h1> },
          { path: '*', element: <h1>outra</h1> },
        ],
      },
    ],
    { initialEntries: ['/own'] },
  )
  const { container, unmount } = render(<RouterProvider router={router} />)
  expect(container.querySelector('header')?.className).toContain('max-lg:hidden')
  expect(container.querySelector('nav')?.className).toContain('max-lg:hidden')
  unmount()
  const { container: other } = renderAt('/')
  expect(other.querySelector('header')?.className).not.toContain('max-lg:hidden')
  expect(other.querySelector('nav')?.className).not.toContain('max-lg:hidden')
})

test('search screen - a route with handle.ownHeader hides only the shell header on a phone, the tab bar stays', () => {
  const router = createMemoryRouter(
    [
      {
        element: <AppShell />,
        children: [{ path: '/own', handle: { ownHeader: true }, element: <h1>busca</h1> }],
      },
    ],
    { initialEntries: ['/own'] },
  )
  const { container } = render(<RouterProvider router={router} />)
  expect(container.querySelector('header')?.className).toContain('max-lg:hidden')
  expect(container.querySelector('nav')?.className).not.toContain('max-lg:hidden')
})

test('criterion 6 - notify.success and notify.error show a toast with the sentence on any route', async () => {
  renderAt('/')
  act(() => {
    notify.success('Feito')
    notify.error('Falhou')
  })
  expect(await screen.findByText('Feito')).toBeTruthy()
  expect(await screen.findByText('Falhou')).toBeTruthy()
})

test('criterion 6 - the toasts are announced politely and a toast goes away by itself', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  try {
    renderAt('/')
    expect(document.querySelector('section[aria-live="polite"]')).toBeTruthy()
    act(() => {
      notify.success('Some sozinho')
    })
    expect(await screen.findByText('Some sozinho')).toBeTruthy()
    await act(async () => {
      await vi.advanceTimersByTimeAsync(6000)
    })
    await waitFor(() => expect(screen.queryByText('Some sozinho')).toBeNull())
  } finally {
    vi.useRealTimers()
  }
})

test('criterion 6 - the "X" of a toast closes it', async () => {
  // jsdom has no pointer capture, which the toast takes on a press (for its swipe to dismiss)
  Element.prototype.setPointerCapture = () => {}
  Element.prototype.releasePointerCapture = () => {}
  renderAt('/')
  act(() => {
    notify.error('Falhou de novo')
  })
  const toast = (await screen.findByText('Falhou de novo')).closest('li') as HTMLElement
  // jsdom does not open popovers, so the layer reads as hidden to the role queries
  await userEvent.click(within(toast).getByRole('button', { name: 'Close toast', hidden: true }))
  await waitFor(() => expect(screen.queryByText('Falhou de novo')).toBeNull())
})

test('AD-083 - the content is capped at 72ch only from lg, so the sticky bars reach the edge on a tablet', () => {
  const { container } = renderAt('/')
  const classes = container.querySelector('main > div')?.className.split(' ') ?? []
  expect(classes).toContain('lg:max-w-[72ch]')
  expect(classes).not.toContain('max-w-[72ch]')
})

test('the scroll root is positioned, so a sr-only (absolute) child cannot make the document scroll', () => {
  const { container } = renderAt('/')
  expect(container.querySelector('main')?.className.split(' ')).toContain('relative')
})

test('the Perfil destination shows the initial of the user, and no photo without one', () => {
  renderAt('/')
  const profile = nav().getByRole('link', { name: 'Perfil' })
  expect(profile.textContent).toContain('S')
  expect(profile.querySelector('img')).toBeNull()
})

test.each([[['STUDENT']], [['STUDENT', 'MODERATOR']]])('criterion 2 - %s has no "Admin" item', (roles) => {
  me.roles = roles
  renderAt('/')
  expect(nav().queryByRole('link', { name: 'Admin' })).toBeNull()
})

test.each(['/admin', '/admin/course'])(
  'criterion 1 - ADMIN has "Admin" after "Perfil", current on %s',
  (path) => {
    me.roles = ['ADMIN']
    renderAt(path)
    const links = nav().getAllByRole('link')
    expect(links.map((link) => link.getAttribute('aria-label')).slice(-2)).toEqual(['Perfil', 'Admin'])
    expect(links.at(-1)?.getAttribute('href')).toBe('/admin')
    expect(links.at(-1)?.getAttribute('aria-current')).toBe('page')
  },
)
