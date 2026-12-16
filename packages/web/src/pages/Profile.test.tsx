import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { Profile } from './Profile'

const api = vi.hoisted(() => ({ me: vi.fn(), courses: vi.fn(), deletion: vi.fn() }))
vi.mock('react-oidc-context', () => ({ useAuth: () => ({ signoutRedirect: vi.fn() }) }))
vi.mock('@/api/generated/clients/getMe', () => ({ getMe: api.me }))
vi.mock('@/api/generated/clients/listCourses', () => ({ listCourses: api.courses }))
vi.mock('@/api/generated/clients/getAccountDeletion', () => ({ getAccountDeletion: api.deletion }))

const answer = (result: unknown) => ({ unwrap: () => Promise.resolve(result) })

beforeEach(() => {
  api.courses.mockReturnValue(answer([]))
  api.deletion.mockReturnValue(answer({ effectiveAt: '2026-12-20T12:00:00Z', eraseContent: false }))
})

function open(roles: string[], banned: boolean) {
  api.me.mockReturnValue(answer({ id: 'a', nickname: 'bia', roles, banned, courseId: null }))
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <Profile />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

test.each([
  ['STUDENT', false, ['Seu perfil', 'Seus dados', 'Excluir conta']],
  ['STUDENT', true, ['Seu perfil', 'Seus dados', 'Excluir conta']],
  ['MODERATOR', false, ['Seu perfil', 'Atalhos', 'Seus dados', 'Excluir conta']],
  ['ADMIN', false, ['Seu perfil', 'Atalhos', 'Seus dados', 'Excluir conta']],
])(
  'criterion 1 - %s (banned: %s) sees the cards in order, with "Sair" beside "Ver como visitante"',
  async (role, banned, titles) => {
    open([role], banned)
    await screen.findByRole('heading', { name: 'Excluir conta' })
    await screen.findByRole('heading', { name: 'Seu perfil' })
    const shown = screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)
    expect(shown).toEqual(titles)
    const visitor = screen.getByRole('link', { name: 'Ver como visitante' })
    const logout = screen.getByRole('button', { name: 'Sair' })
    expect(visitor.nextElementSibling).toBe(logout)
  },
)

test('"Ver como visitante" opens the own public page as a visitor', async () => {
  open(['STUDENT'], false)
  const link = await screen.findByRole('link', { name: 'Ver como visitante' })
  expect(link.getAttribute('href')).toBe('/users/a')
})
