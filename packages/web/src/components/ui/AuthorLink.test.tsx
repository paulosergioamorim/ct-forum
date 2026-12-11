import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { AuthorLink } from './AuthorLink'
import { Avatar } from './Avatar'

describe('AuthorLink', () => {
  it('leads to the profile of the author', () => {
    render(
      <MemoryRouter>
        <AuthorLink author={{ id: 'u1' }}>@bia</AuthorLink>
      </MemoryRouter>,
    )
    expect(screen.getByRole('link', { name: '@bia' }).getAttribute('href')).toBe('/users/u1')
  })

  it('is plain text when there is no author', () => {
    render(
      <MemoryRouter>
        <AuthorLink author={null}>@usuário removido</AuthorLink>
      </MemoryRouter>,
    )
    expect(screen.queryByRole('link')).toBeNull()
    expect(screen.getByText('@usuário removido')).toBeTruthy()
  })
})

describe('Avatar', () => {
  it('shows the photo when there is one', () => {
    const { container } = render(<Avatar nickname="bia" avatarUrl="https://files/bia.jpg" />)
    expect(container.querySelector('img')?.getAttribute('src')).toBe('https://files/bia.jpg')
  })

  it('shows the initial of the nickname without a photo', () => {
    const { container } = render(<Avatar nickname="bia" />)
    expect(container.querySelector('img')).toBeNull()
    expect(container.textContent).toBe('B')
  })

  it('shows ? for nobody', () => {
    const { container } = render(<Avatar />)
    expect(container.textContent).toBe('?')
  })
})
