import { render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { expect, test, vi } from 'vitest'
import { RouteError } from './RouteError'

function Broken(): never {
  throw new Error('chunk is gone')
}

test('a route that breaks shows one sentence and a button to reload, not the router default', () => {
  vi.spyOn(console, 'error').mockImplementation(() => {})
  const router = createMemoryRouter([{ path: '/', Component: Broken, ErrorBoundary: RouteError }])
  render(<RouterProvider router={router} />)
  expect(screen.getByRole('alert').textContent).toContain('Não foi possível abrir esta página')
  expect(screen.getByRole('button', { name: 'Recarregar' })).toBeTruthy()
  expect(screen.queryByText('chunk is gone')).toBeNull()
})
