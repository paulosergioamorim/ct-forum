import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import axe from 'axe-core'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { notify } from '@/lib/notify'
import { AppShell } from './AppShell'

const { me, getMe } = vi.hoisted(() => {
  const me = { nickname: 'student', roles: ['STUDENT'] }
  return { me, getMe: { data: me as typeof me | undefined } }
})
vi.mock('@/api/generated/hooks/useGetMe', () => ({ useGetMe: () => getMe }))
vi.mock('@/api/generated/hooks/useGetUnreadNotificationCount', () => ({
  useGetUnreadNotificationCount: () => ({ data: { count: 3 } }),
}))

beforeEach(() => {
  me.roles = ['STUDENT']
  getMe.data = me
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

test('the shell has the four destinations, in order, going to their routes', () => {
  renderAt('/')
  const links = nav().getAllByRole('link')
  expect(links.map((l) => l.getAttribute('aria-label'))).toEqual([
    'Início',
    'Buscar',
    'Criar post',
    'Configurações',
  ])
  expect(links.map((l) => l.getAttribute('href'))).toEqual(['/', '/search', '/new', '/settings'])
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

test('criterion 11 - the nav lists neither Notificações nor Perfil, and no item is current on /notifications or /profile', () => {
  const { unmount } = renderAt('/notifications')
  expect(nav().queryByRole('link', { name: 'Notificações' })).toBeNull()
  expect(nav().queryByRole('link', { name: /^Perfil/ })).toBeNull()
  expect(
    nav()
      .queryAllByRole('link')
      .filter((link) => link.getAttribute('aria-current')),
  ).toEqual([])
  unmount()
  renderAt('/profile')
  expect(
    nav()
      .queryAllByRole('link')
      .filter((link) => link.getAttribute('aria-current')),
  ).toEqual([])
})

test('criterion 1 - Configurações is current on /settings', () => {
  renderAt('/settings')
  const link = nav().getByRole('link', { name: 'Configurações' })
  expect(link.getAttribute('aria-current')).toBe('page')
  expect(link.querySelector('svg')).toBeTruthy()
})

test('the header shows the mark, the theme button, the notifications with their count and the avatar of the user', () => {
  renderAt('/')
  const header = within(screen.getByRole('banner'))
  expect(header.getByText('CT')).toBeTruthy()
  expect(header.getByRole('button', { name: 'Alternar tema claro e escuro' })).toBeTruthy()
  expect(header.getByRole('link', { name: 'Notificações, 3 não lidas' })).toBeTruthy()
  const profile = header.getByRole('link', { name: 'Perfil de @student' })
  expect(profile.getAttribute('href')).toBe('/profile')
  expect(header.queryByText('@student')).toBeNull()
})

test('criterion 11 - the avatar is the last item of the header and is the current page on /profile', () => {
  const { unmount } = renderAt('/')
  const links = within(screen.getByRole('banner')).getAllByRole('link')
  expect(links.at(-1)?.getAttribute('aria-label')).toBe('Perfil de @student')
  expect(links.at(-1)?.getAttribute('aria-current')).toBeNull()
  unmount()
  renderAt('/profile')
  expect(
    within(screen.getByRole('banner'))
      .getByRole('link', { name: 'Perfil de @student' })
      .getAttribute('aria-current'),
  ).toBe('page')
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
  expect(container.querySelector('header')?.className).toContain('max-md:hidden')
  expect(container.querySelector('nav')?.className).toContain('max-md:hidden')
  unmount()
  const { container: other } = renderAt('/')
  expect(other.querySelector('header')?.className).not.toContain('max-md:hidden')
  expect(other.querySelector('nav')?.className).not.toContain('max-md:hidden')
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
  expect(container.querySelector('header')?.className).toContain('max-md:hidden')
  expect(container.querySelector('nav')?.className).not.toContain('max-md:hidden')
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

test('AD-083, AD-102 - the content is capped only from md, so the sticky bars reach the edge on a phone', () => {
  const { container } = renderAt('/')
  const classes = container.querySelector('main > div')?.className.split(' ') ?? []
  expect(classes).toContain('md:max-w-[56rem]')
  expect(classes.filter((name) => name.startsWith('max-w-'))).toEqual([])
})

test('the scroll root is positioned, so a sr-only (absolute) child cannot make the document scroll', () => {
  const { container } = renderAt('/')
  expect(container.querySelector('[data-scroll-root]')?.className.split(' ')).toContain('relative')
})

const sideColumn = () => screen.getByRole('complementary', { name: 'Painel lateral' })

test('criteria 2 and 7 - the right column shows the card of the viewer, from 1280 px only', () => {
  renderAt('/')
  expect(sideColumn().className.split(' ')).toEqual(expect.arrayContaining(['hidden', 'xl:block']))
  expect(
    within(sideColumn())
      .getByRole('link', { name: /@student/ })
      .getAttribute('href'),
  ).toBe('/profile')
})

test('criterion 9 - with no answer of getMe the right column is empty', () => {
  getMe.data = undefined
  renderAt('/')
  expect(sideColumn().textContent).toBe('')
})

test('the avatar of the header shows the initial of the user, and no photo without one', () => {
  renderAt('/')
  const profile = within(screen.getByRole('banner')).getByRole('link', { name: 'Perfil de @student' })
  expect(profile.textContent).toContain('S')
  expect(profile.querySelector('img')).toBeNull()
})

test.each([[['STUDENT']], [['STUDENT', 'MODERATOR']]])('criterion 2 - %s has no "Admin" item', (roles) => {
  me.roles = roles
  renderAt('/')
  expect(nav().queryByRole('link', { name: 'Admin' })).toBeNull()
})

test.each(['/admin', '/admin/course'])(
  'criterion 1 - ADMIN has "Admin" after "Configurações", current on %s',
  (path) => {
    me.roles = ['ADMIN']
    renderAt(path)
    const links = nav().getAllByRole('link')
    expect(links.map((link) => link.getAttribute('aria-label')).slice(-2)).toEqual(['Configurações', 'Admin'])
    expect(links.at(-1)?.getAttribute('href')).toBe('/admin')
    expect(links.at(-1)?.getAttribute('aria-current')).toBe('page')
  },
)

test('a page that comes in starts at the top of the scroll root', async () => {
  const { container } = renderAt('/')
  const root = container.querySelector('[data-scroll-root]') as HTMLElement
  root.scrollTop = 900
  await userEvent.click(nav().getByRole('link', { name: 'Buscar' }))
  await waitFor(() => expect(root.scrollTop).toBe(0))
})

test('while a route loader is still reading, a bar tells the click was heard and the old page stays', async () => {
  let finish = () => {}
  const router = createMemoryRouter(
    [
      {
        element: <AppShell />,
        children: [
          { path: '/', element: <h1>início</h1> },
          {
            path: '/slow',
            element: <h1>lenta</h1>,
            loader: () => new Promise((resolve) => (finish = () => resolve(null))),
          },
        ],
      },
    ],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
  expect(screen.queryByRole('progressbar')).toBeNull()

  void router.navigate('/slow')
  expect(await screen.findByRole('progressbar', { name: 'Abrindo a página' })).toBeTruthy()
  expect(screen.getByRole('heading', { name: 'início' })).toBeTruthy()
  expect(screen.getByRole('main').getAttribute('aria-busy')).toBe('true')

  finish()
  expect(await screen.findByRole('heading', { name: 'lenta' })).toBeTruthy()
  await waitFor(() => expect(screen.queryByRole('progressbar')).toBeNull())
})
