import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { accountStatus } from './accountStatus'
import { RequireLogin } from './RequireLogin'

const auth = vi.hoisted(() => ({ current: {} as Record<string, unknown> }))
vi.mock('react-oidc-context', () => ({ useAuth: () => auth.current }))

const signinRedirect = vi.fn()

function renderAt(path: string) {
  const router = createMemoryRouter(
    [{ element: <RequireLogin />, children: [{ path: '*', element: <p>inside</p> }] }],
    {
      initialEntries: [path],
    },
  )
  render(<RouterProvider router={router} />)
}

beforeEach(() => {
  signinRedirect.mockReset()
  auth.current = {
    isLoading: false,
    isAuthenticated: false,
    activeNavigator: undefined,
    error: undefined,
    signinRedirect,
  }
})

test('an anonymous visitor on /posts/abc is sent to the login that returns to /posts/abc', () => {
  renderAt('/posts/abc?x=1')
  expect(signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/posts/abc?x=1' } })
})

test('while the callback is being exchanged nobody is redirected', () => {
  auth.current = { ...auth.current, isLoading: true }
  renderAt('/?code=a&state=b')
  expect(signinRedirect).not.toHaveBeenCalled()
})

test('a logged-in user sees the page', () => {
  auth.current = { ...auth.current, isAuthenticated: true }
  renderAt('/')
  expect(screen.getByText('inside')).toBeTruthy()
  expect(signinRedirect).not.toHaveBeenCalled()
})

test('a login error is shown with a retry, not a redirect loop', () => {
  auth.current = { ...auth.current, error: new Error('invalid_grant') }
  renderAt('/')
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeTruthy()
  expect(signinRedirect).not.toHaveBeenCalled()
})

// last: the mark lasts as long as the page, as in the app
test('criteria 17 and 18 - a deleted account sees its screen instead of any route, and can leave', async () => {
  const signoutRedirect = vi.fn()
  auth.current = { ...auth.current, isAuthenticated: true, signoutRedirect }
  renderAt('/admin')
  expect(screen.getByText('inside')).toBeTruthy()
  act(() => accountStatus.markDeleted())
  expect(screen.queryByText('inside')).toBeNull()
  expect(screen.getByRole('heading', { name: 'Conta excluída' })).toBeTruthy()
  expect(
    screen.getByText('Os dados desta conta foram apagados do fórum e ela não pode mais ser usada.'),
  ).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
  expect(signoutRedirect).toHaveBeenCalledOnce()
  expect(signinRedirect).not.toHaveBeenCalled()
})
