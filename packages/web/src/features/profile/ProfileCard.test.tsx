import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { expect, test } from 'vitest'
import { ProfileCard } from './ProfileCard'

type Me = Parameters<typeof ProfileCard>[0]['me']

const show = (me: Partial<Me>) =>
  render(
    <MemoryRouter>
      <ProfileCard me={{ nickname: 'ana', about: null, avatarUrl: undefined, ...me } as Me} />
    </MemoryRouter>,
  )

test('criteria 7 and 8 - photo, nickname and about, leading to /profile', () => {
  const { container } = show({ about: 'Monitora de Cálculo', avatarUrl: 'https://f/a.jpg' })
  const card = screen.getByRole('link')
  expect(card.getAttribute('href')).toBe('/profile')
  expect(card.textContent).toBe('@anaMonitora de Cálculo')
  expect(container.querySelector('img')?.getAttribute('src')).toBe('https://f/a.jpg')
})

test.each([null, '', '   '])(
  'criterion 7 - an empty about (%j) has no line, and no photo is the initial',
  (about) => {
    const { container } = show({ about })
    expect(screen.getByRole('link').textContent).toBe('A@ana')
    expect(container.querySelectorAll('a > span > span')).toHaveLength(1)
  },
)
