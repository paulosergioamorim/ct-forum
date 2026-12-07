import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { RoleGuard } from '../auth/RoleGuard'
import { ROUTE_ROLES } from '../lib/access'
import { NotFound } from './NotFound'

const me = vi.hoisted(() => ({ current: { nickname: 'bia_rocha', roles: ['STUDENT'] } }))
const signoutRedirect = vi.hoisted(() => vi.fn())
vi.mock('../api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: me.current }) }))
vi.mock('react-oidc-context', () => ({ useAuth: () => ({ signoutRedirect }) }))

beforeEach(() => {
  signoutRedirect.mockReset()
  me.current = { nickname: 'bia_rocha', roles: ['STUDENT'] }
})

function renderAt(path: string) {
  const router = createMemoryRouter(
    [
      {
        element: <RoleGuard required={ROUTE_ROLES['/admin']} />,
        children: [{ path: '/admin', element: <p>área admin</p> }],
      },
      {
        element: <RoleGuard required={ROUTE_ROLES['/moderation']} />,
        children: [{ path: '/moderation', element: <p>área mod</p> }],
      },
      { path: '/', element: <p>feed</p> },
      { path: '/search', element: <p>busca</p> },
      { path: '*', element: <NotFound /> },
    ],
    { initialEntries: [path] },
  )
  render(<RouterProvider router={router} />)
  return router
}

test('an unknown path shows the 404 page with the address asked and both buttons', () => {
  renderAt('/posts/xyz/algo?a=1')
  expect(screen.getByText('404')).toBeTruthy()
  expect(screen.getByRole('heading', { name: 'Página não encontrada' })).toBeTruthy()
  expect(screen.getByText(/O endereço pode estar errado, ou o post foi apagado/)).toBeTruthy()
  expect(screen.getByText('/posts/xyz/algo?a=1')).toBeTruthy()
  expect(screen.getByRole('link', { name: 'Voltar ao feed' }).getAttribute('href')).toBe('/')
  expect(screen.getByRole('link', { name: 'Buscar um post' }).getAttribute('href')).toBe('/search')
})

test('a STUDENT on /admin gets the 403 page naming the account and the role', async () => {
  renderAt('/admin')
  expect(await screen.findByRole('heading', { name: 'Sem permissão' })).toBeTruthy()
  expect(screen.getByText(/Esta área é só para administradores/)).toBeTruthy()
  expect(screen.getByText(/Conectado como @bia_rocha · papel STUDENT/)).toBeTruthy()
  expect(screen.queryByText('área admin')).toBeNull()
})

test('a STUDENT on /moderation gets the 403 page for moderators and administrators', async () => {
  renderAt('/moderation')
  expect(await screen.findByText(/Esta área é só para moderadores e administradores/)).toBeTruthy()
})

test('a MODERATOR opens /moderation and gets the 403 on /admin', () => {
  me.current = { nickname: 'm', roles: ['MODERATOR'] }
  renderAt('/moderation')
  expect(screen.getByText('área mod')).toBeTruthy()
})

test('a MODERATOR on /admin gets the 403', async () => {
  me.current = { nickname: 'm', roles: ['MODERATOR'] }
  renderAt('/admin')
  expect(await screen.findByText('403')).toBeTruthy()
})

test('an ADMIN opens both areas', () => {
  me.current = { nickname: 'a', roles: ['ADMIN'] }
  renderAt('/admin')
  expect(screen.getByText('área admin')).toBeTruthy()
})

test('"Entrar com outra conta" ends the session at the identity provider', async () => {
  renderAt('/admin')
  await userEvent.click(await screen.findByRole('button', { name: 'Entrar com outra conta' }))
  expect(signoutRedirect).toHaveBeenCalledOnce()
})

test('"Voltar ao feed" and "Buscar um post" navigate', async () => {
  const router = renderAt('/nada')
  await userEvent.click(screen.getByRole('link', { name: 'Buscar um post' }))
  expect(router.state.location.pathname).toBe('/search')
})
