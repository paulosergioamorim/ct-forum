import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { expect, test } from 'vitest'
import type { UserProfileResponse } from '@/api/generated/types/UserProfileResponse'
import { PublicProfile } from './PublicProfile'

const user: UserProfileResponse = {
  id: 'u1',
  nickname: 'bia',
  courseId: 'c1',
  about: null,
  bio: null,
  createdAt: '2026-12-11T16:00:00Z',
}

function show(extra: Partial<UserProfileResponse>, isMine = false, courseName: string | null = 'Física') {
  return render(
    <MemoryRouter>
      <PublicProfile user={{ ...user, ...extra }} courseName={courseName} isMine={isMine} />
    </MemoryRouter>,
  )
}

test('criterion 27 - nickname, course, join date, about and the bio as Markdown', () => {
  show({
    about: 'Estudo Física',
    bio: '**negrito** e [um link](https://ufmg.br)',
    avatarUrl: 'https://f/b.jpg',
  })
  expect(screen.getByRole('heading', { name: '@bia' })).toBeTruthy()
  expect(screen.getByText('Física ·')).toBeTruthy()
  expect(screen.getByText(/Entrou em dezembro de 2026/)).toBeTruthy()
  expect(screen.getByText('Estudo Física')).toBeTruthy()
  expect(screen.getByText('negrito').tagName).toBe('STRONG')
  expect(document.querySelector('img')?.getAttribute('src')).toBe('https://f/b.jpg')
})

test('criterion 27 - no photo shows the initial of the nickname', () => {
  const { container } = show({})
  expect(container.querySelector('img')).toBeNull()
  expect(screen.getByText('B')).toBeTruthy()
})

test('criterion 28 - nothing filled in shows no empty section and no invitation to others', () => {
  const { container } = show({})
  expect(container.querySelectorAll('p').length).toBe(1) // only the course and the date
  expect(screen.queryByText('Conte algo sobre você.')).toBeNull()
  expect(screen.queryByRole('link', { name: 'Editar' })).toBeNull()
})

test('criterion 29 - the owner has "Editar" and the invitation, both leading to /profile', () => {
  show({ about: 'oi' }, true)
  expect(screen.getByRole('link', { name: 'Editar' }).getAttribute('href')).toBe('/profile')
  expect(screen.getByRole('link', { name: 'Conte algo sobre você.' }).getAttribute('href')).toBe('/profile')
})

test('criterion 29 - the owner with everything filled in is not invited', () => {
  show({ about: 'oi', bio: 'texto' }, true)
  expect(screen.queryByText('Conte algo sobre você.')).toBeNull()
})
