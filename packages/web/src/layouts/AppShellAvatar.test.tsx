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

test('criterion 32 - the avatar of the header shows the photo of the user and goes to /profile', () => {
  const router = createMemoryRouter(
    [{ element: <AppShell />, children: [{ path: '*', element: <h1>página</h1> }] }],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
  const profile = within(screen.getByRole('banner')).getByRole('link', { name: 'Perfil de @student' })
  expect(profile.querySelector('img')?.getAttribute('src')).toBe('https://f/s.jpg')
  expect(profile.getAttribute('href')).toBe('/profile')
})
