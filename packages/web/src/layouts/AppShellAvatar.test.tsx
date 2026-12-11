import { render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { expect, test, vi } from 'vitest'
import { AppShell } from './AppShell'

vi.mock('@/api/generated/hooks/useGetMe', () => ({
  useGetMe: () => ({ data: { nickname: 'student', roles: ['STUDENT'], avatarUrl: 'https://f/s.jpg' } }),
}))
vi.mock('@/api/generated/hooks/useGetUnreadNotificationCount', () => ({
  useGetUnreadNotificationCount: () => ({ data: { count: 0 } }),
}))

test('criterion 32 - the Perfil destination shows the photo of the user and still goes to /profile', () => {
  const router = createMemoryRouter(
    [{ element: <AppShell />, children: [{ path: '*', element: <h1>página</h1> }] }],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
  const nav = within(screen.getByRole('navigation', { name: 'Navegação principal' }))
  const profile = nav.getByRole('link', { name: 'Perfil' })
  expect(profile.querySelector('img')?.getAttribute('src')).toBe('https://f/s.jpg')
  expect(profile.getAttribute('href')).toBe('/profile')
})
