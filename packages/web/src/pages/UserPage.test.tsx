import { render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { UserPage } from './UserPage'

const user = vi.hoisted(() => ({ current: {} as Record<string, unknown> }))
vi.mock('@/api/generated/hooks/useGetUser', () => ({ useGetUser: () => user.current }))
vi.mock('@/api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: { id: 'u1' } }) }))
vi.mock('@/api/generated/hooks/useListCourses', () => ({
  useListCourses: () => ({ data: [{ id: 'c1', name: 'Física' }] }),
}))

const profile = {
  id: 'u1',
  nickname: 'bia',
  courseId: 'c1',
  about: null,
  bio: null,
  createdAt: '2026-12-11T16:00:00Z',
}

function failure(status: number) {
  return new ResponseError({
    data: { status, title: 't', code: status === 404 ? 'user_not_found' : 'unknown', detail: 'Falhou.' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

function open(address = '/users/u1') {
  const router = createMemoryRouter([{ path: '/users/:userId', element: <UserPage /> }], {
    initialEntries: [address],
  })
  return render(<RouterProvider router={router} />)
}

beforeEach(() => {
  user.current = { data: profile, error: null, isPending: false, refetch: vi.fn() }
})

test('criterion 27 - a user is shown with the course name found in the courses', () => {
  open()
  expect(screen.getByRole('heading', { name: '@bia' })).toBeTruthy()
  expect(screen.getByText(/Física/)).toBeTruthy()
})

test('criterion 29 - the own id shows "Editar"', () => {
  open()
  expect(screen.getByRole('link', { name: 'Editar' })).toBeTruthy()
})

test('the own id seen "como=visitante" shows no "Editar" but keeps the invite', () => {
  open('/users/u1?como=visitante')
  expect(screen.getByRole('link', { name: 'Conte algo sobre você.' })).toBeTruthy()
  expect(screen.getByRole('heading', { name: '@bia' })).toBeTruthy()
  expect(screen.queryByRole('link', { name: 'Editar' })).toBeNull()
})

test('criterion 30 - loading shows the loading state', () => {
  user.current = { data: undefined, error: null, isPending: true, refetch: vi.fn() }
  open()
  expect(screen.queryByRole('heading', { name: '@bia' })).toBeNull()
  expect(screen.queryByRole('alert')).toBeNull()
})

test('criterion 30 - 404 user_not_found shows the not-found page', () => {
  user.current = { data: undefined, error: failure(404), isPending: false, refetch: vi.fn() }
  open()
  expect(screen.getByText('Página não encontrada')).toBeTruthy()
})

test('criterion 30 - an address that is not an id shows the not-found page too', () => {
  user.current = { data: undefined, error: failure(400), isPending: false, refetch: vi.fn() }
  open()
  expect(screen.getByText('Página não encontrada')).toBeTruthy()
})

test('criterion 30 - any other error shows the error and "Tentar novamente"', () => {
  user.current = { data: undefined, error: failure(500), isPending: false, refetch: vi.fn() }
  open()
  expect(screen.getByRole('alert').textContent).toContain('Falhou.')
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeTruthy()
})
